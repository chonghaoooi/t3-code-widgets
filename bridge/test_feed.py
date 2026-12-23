"""Fixture tests deliberately avoid reading real messages or project contents."""
import datetime as dt
from pathlib import Path
import sqlite3
import tempfile
import unittest
from unittest.mock import patch
import json
from feed import snapshot, changes, widget_status, encode, dashboard_limits
from credits import CreditCache, balance, reading
from agent import timeline

class FeedTest(unittest.TestCase):
    def test_private_connect_page_uses_installed_host_only(self):
        from feed import Handler, ThreadingHTTPServer
        import hashlib
        import threading
        from http.client import HTTPConnection
        server=ThreadingHTTPServer(("127.0.0.1",0),Handler)
        server.owner=hashlib.sha256(b"fixture").hexdigest()
        server.mac="studio.example.ts.net"
        thread=threading.Thread(target=server.serve_forever,kwargs={"poll_interval":0.01},daemon=True)
        thread.start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        for user,expected in [("",403),("other",403),("fixture",200)]:
            conn=HTTPConnection(*server.server_address,timeout=2)
            conn.request("GET","/connect",headers={"Tailscale-User-Login":user,"Host":"wrong.example.ts.net"})
            reply=conn.getresponse()
            body=reply.read().decode()
            conn.close()
            self.assertEqual(reply.status,expected)
            self.assertIn("no-store",reply.getheader("Cache-Control"))
            self.assertEqual(reply.getheader("Referrer-Policy"),"no-referrer")
            self.assertNotIn("wrong.example.ts.net",body)
            self.assertEqual("studio.example.ts.net" in body,user=="fixture")
            if user=="fixture":
                self.assertIn('href="t3widgets://connect/studio.example.ts.net"',body)
                self.assertNotIn("environment",body)

    def test_connect_page_requires_machine_dns(self):
        from feed import connect_page
        for host in ("bad", "a.test.ts.net:9453","https://mac.example.ts.net","host.example.org",
                     "x-1..ts.net","-a.example.ts.net","<b>x</b>.example.ts.net"):
            with self.assertRaises(ValueError):
                connect_page(host)

    def test_status_groups(self):
        with tempfile.TemporaryDirectory() as folder:
            path=Path(folder)
            (path/'environment-id').write_text('mac')
            db=sqlite3.connect(path/'statev2.sqlite')
            db.executescript("""
            create table projection_projects(project_id, title, deleted_at, archived_at);
            insert into projection_projects values('project','Studio',null,null);
            create table orchestration_v2_projection_threads(thread_id, title, project_id, updated_at, deleted_at, archived_at, payload_json);
            create table orchestration_v2_projection_runs(thread_id, status, completed_at, ordinal);
            create table orchestration_v2_projection_runtime_requests(thread_id, status, kind, created_at);
            insert into orchestration_v2_projection_threads values
                ('1','Hello','project','1',null,null,'{}'),
                ('2','Active','project','2',null,null,'{}'),
                ('3','Question','project','3',null,null,'{}'),
                ('4','Unlisted','project','4',null,null,'{"lineage":{"relationshipToParent":"subagent"}}'),
                ('5','Side','project','5',null,null,'{"lineage":{"sideChat":true}}'),
                ('6','Deleted','project','6','yes',null,'{}'),
                ('7','Archive','project','7',null,'yes','{}'),
                ('8','Approval','project','8',null,null,'{}');
            insert into orchestration_v2_projection_runs values
                ('2','running',null,1),('2','queued',null,2),
                ('3','running',null,1),('4','running',null,1),('5','running',null,1),
                ('6','running',null,1),('7','running',null,1),('8','waiting',null,1);
            insert into orchestration_v2_projection_runtime_requests values
                ('2','resolved','command','1'),('3','pending','user_input','1'),('8','pending','command','1');
            alter table orchestration_v2_projection_runs add column run_id;
            alter table orchestration_v2_projection_runs add column requested_at;
            alter table orchestration_v2_projection_runs add column payload_json default '{}';
            update orchestration_v2_projection_runs set run_id=thread_id||'-'||ordinal;
            update orchestration_v2_projection_runs set payload_json='{"modelSelection":{"model":"gpt-6.3-astra"}}' where thread_id='2';
            create table orchestration_v2_projection_turn_items(run_id,type,status,payload_json);
            insert into orchestration_v2_projection_turn_items values
                ('2-1','command_execution','running','private command'),
                ('2-1','file_change','completed','private path');
            alter table orchestration_v2_projection_turn_items add column thread_id;
            alter table orchestration_v2_projection_turn_items add column updated_at;
            create table orchestration_v2_projection_messages(thread_id, role, updated_at, payload_json);
            """)
            now=dt.datetime.now(dt.timezone.utc).isoformat()
            db.execute("insert into orchestration_v2_projection_runs values('1','completed',?,1,'1-1',datetime(?,'-2 minutes'),'{}')",(now,now))
            db.execute("insert into orchestration_v2_projection_runs values('1','failed',?,2,'1-2',?,'{}')",(now,now))
            db.commit()
            db.close()
            status=snapshot(path)
            self.assertEqual(status['week'],[0,0,0,0,0,0,1])
            self.assertEqual(status['counts'],dict(running=1,inbox=2,recent=4,finished=0,recentThreads=4))
            self.assertEqual([x['state'] for x in status['inbox']],['Approval','Question'])
            self.assertEqual(status['running'][0]['state'],'Running')
            self.assertEqual(len(status['recent']),3)
            self.assertEqual([x['state'] for x in status['recentThreads']],['Approval','Question','Running','Failed'])
            self.assertTrue(all(set(x)=={'id','title','state','changed'} for x in status['recentThreads']))
            self.assertNotIn('agent',status)
            with sqlite3.connect(path/'statev2.sqlite') as db:
                db.execute("alter table orchestration_v2_projection_turn_items add column ordinal")
                db.execute("alter table orchestration_v2_projection_turn_items add column parent_item_id")
                db.execute("insert into orchestration_v2_projection_turn_items values(?,?,?,?,?,?,?,?)",
                           ('2-1','assistant_message','completed','{"text":"Testing now"}','2','1',12,None))
            active=snapshot(path,include_agent=True)['agent']
            self.assertEqual(active['id'],'2')
            self.assertEqual(active['lines'],[{'text':'Testing now'}])
            self.assertEqual(status['failedToday'],1)
            self.assertAlmostEqual(status['medianSeconds'],120,delta=1)
            self.assertEqual(status['models'],[{'model':'Default','runs':1}])
            self.assertEqual(status['running'][0]['model'],'gpt-6.3-astra')
            self.assertEqual(status['running'][0]['tools'],2)
            self.assertEqual(status['running'][0]['phase'],'Terminal')
            self.assertEqual(status['inbox'][0]['waiting'],'1')
            self.assertNotIn('private',str(status))
            self.assertNotIn('run_id',str(status))
            # A newer failed run hides the old success, as do follow-ups and requests.
            self.assertEqual(status['finished'],[])
            with sqlite3.connect(path/'statev2.sqlite') as db:
                for i in range(1,9):
                    db.execute("insert into orchestration_v2_projection_threads values(?,?,'project',?,null,null,'{}')",
                               ('f'+str(i),'Ready '+str(i),str(9-i)))
                    db.execute("insert into orchestration_v2_projection_runs values(?,'completed',?,1,?,?,'{}')",
                               ('f'+str(i),f'2025-04-01T10:0{i}:00Z','f'+str(i)+'-1',now))
                db.execute("insert into orchestration_v2_projection_runs values('f8','queued',null,2,'f8-2',?,'{}')",(now,))
                db.execute("insert into orchestration_v2_projection_runtime_requests values('f7','pending','command','1')")
                db.execute("insert into orchestration_v2_projection_runs values('f6','completed','2025-04-01T10:09:00Z',2,'f6-2',?,'{}')",(now,))
            status=snapshot(path)
            self.assertEqual(len(status['recentThreads']),8)
            self.assertEqual(status['counts']['recentThreads'],12)
            self.assertEqual(len(status['recent']),3)
            self.assertEqual(status['recentThreads'][1],dict(id='f1',title='Ready 1',state='Completed',changed='8'))
            self.assertEqual(status['counts']['finished'],6)
            self.assertEqual([x['id'] for x in status['finished']],['f6','f5','f4','f3','f2'])
            self.assertEqual(status['finished'][0],dict(id='f6',title='Ready 6',ended='2025-04-01T10:09:00Z'))
            with sqlite3.connect(path/'statev2.sqlite') as db:
                db.execute("insert into orchestration_v2_projection_runs values('f6','running',null,3,'f6-3',?,'{}')",(now,))
            self.assertEqual(snapshot(path)['finished'][0]['id'],'f5')
            with sqlite3.connect(path/'statev2.sqlite') as db:
                for i,state in enumerate(['queued','preparing','starting','waiting','interrupted','cancelled','rolled_back',None]):
                    tid='new'+str(i)
                    db.execute("insert into orchestration_v2_projection_threads values(?,?,'project',?,null,null,'{}')",
                               (tid,'  Test  thread  ','z'+str(8-i)))
                    if state:
                        db.execute("insert into orchestration_v2_projection_runs values(?,?,null,1,?,?,'{}')",
                                   (tid,state,tid,now))
                db.execute("insert into orchestration_v2_projection_runtime_requests values('new0','pending','auth_refresh','3')")
            status=snapshot(path)
            self.assertEqual([x['state'] for x in status['recentThreads']],
                             ['Queued','Preparing','Starting','Waiting','Interrupted','Cancelled','Rolled back','Idle'])
            self.assertEqual(status['recentThreads'][0]['title'],'Test thread')
            self.assertEqual(status['counts']['recent'],18)
            with sqlite3.connect(path/'statev2.sqlite') as db:
                db.executescript("""
                insert into orchestration_v2_projection_runtime_requests values
                  ('new0','pending','file-change','1'),('new0','pending','user_input','2'),
                  ('new1','pending','mcp-elicitation','1'),('new2','pending','permission','1');
                insert into orchestration_v2_projection_turn_items(run_id,type,status,payload_json,thread_id,updated_at) values
                  ('new3','secret_request','waiting','{}','new3','1'),
                  ('new4','secret_request','waiting','{}','new4','1'),
                  ('new5','link_request','waiting','{}','new5','1'),
                  ('new6','link_request','waiting','{}','new6','1');
                insert into orchestration_v2_projection_messages values('new6','user','2','{"createdBy":"user"}');
                """)
            self.assertEqual([x['state'] for x in snapshot(path)['recentThreads']],
                             ['Approval','Approval','Approval','Question','Interrupted','Question','Rolled back','Idle'])
            self.assertEqual(snapshot(path)['counts']['inbox'],8)
            with sqlite3.connect(path/'statev2.sqlite') as db:
                db.execute("delete from orchestration_v2_projection_runtime_requests")
            status=snapshot(path)
            self.assertEqual([(x['id'],x['waiting']) for x in status['inbox'][:2]],[('new3','1'),('new5','1')])

    def test_limits_only_export_tightest_fresh_default_window(self):
        now=dt.datetime(2026,1,1,tzinfo=dt.timezone.utc).timestamp()
        with tempfile.TemporaryDirectory() as folder:
            root=Path(folder)
            self.assertEqual(dashboard_limits(root,now),{})
            sample={'account':'private','usageLimits':{'checkedAt':'2026-01-01T00:00:00.000Z','windows':[
                {'kind':'session','id':'private','usedPercent':0},
                {'kind':'weekly','usedPercent':100,'resetsAt':'2026-01-01T00:10:00Z'}]}}
            (root/'codex.json').write_text(json.dumps(sample))
            (root/'claudeAgent.json').write_text('broken')
            (root/'codex-other.json').write_text(json.dumps(sample))
            self.assertEqual(dashboard_limits(root,now),{'codex':dict(kind='weekly',left=0,reset=now+600)})
            self.assertEqual(dashboard_limits(root,now+601),{})
            sample['usageLimits']['windows'][0]['usedPercent']=72.5
            sample['usageLimits']['windows'][1]['usedPercent']=30
            sample['usageLimits']['windows'][1]['resetsAt']='2026-01-05T00:00:00Z'
            (root/'claudeAgent.json').write_text(json.dumps(sample))
            self.assertEqual(dashboard_limits(root,now+5)['claude'],dict(kind='session',left=27.5,reset=0))
            self.assertEqual(dashboard_limits(root,now+901),
                             {'claude':dict(kind='session',left=27.5,reset=0,savedAt=now)})
            self.assertEqual(dashboard_limits(root,now+86400),{})
            self.assertEqual(dashboard_limits(root,now-10),{})

    def test_invalid_percentages_do_not_become_real_limits(self):
        for invalid in (None,'private',True,-1,101,float('nan')):
            with tempfile.TemporaryDirectory() as folder:
                root=Path(folder)
                (root/'codex.json').write_text(json.dumps({'usageLimits':{
                    'checkedAt':'1970-01-01T00:00:00Z','windows':[{'kind':'weekly','usedPercent':invalid}]}}))
                self.assertEqual(dashboard_limits(root,1),{})

    def test_stream(self):
        values=iter([{'a':1},{'a':1},{'a':2}])
        stream=changes(lambda:next(values),interval=0,heartbeat=0)
        self.assertEqual(next(stream),b'data: {"a":1}\n\n')
        self.assertEqual(next(stream),b': alive\n\n')
        self.assertEqual(next(stream),b'data: {"a":2}\n\n')

    def test_efficient_stream_suppresses_timestamp_churn(self):
        def sample(second,state='Running'):
            return {'recentThreads':[{'changed':str(second),'state':state}]}
        # Even a busy thread should only send clock changes once per minute.
        values=[sample(i) for i in range(0,65,5)]+[sample(65,'Question')]*19
        with patch('feed.time.monotonic',side_effect=range(0,160,5)):
            stream=changes(iter(values).__next__,interval=0,heartbeat=90,efficient=True)
            self.assertIn(b'"changed":"0"',next(stream))
            self.assertIn(b'"changed":"60"',next(stream))
            self.assertIn(b'"state":"Question"',next(stream))
            self.assertEqual(next(stream),b': alive\n\n')

    def test_idle_stream_and_legacy_timeout(self):
        for efficient,period in [(True,90),(False,20)]:
            with patch('feed.time.monotonic',side_effect=range(0,361,5)) as clock:
                stream=changes(lambda:{'idle':True},interval=0,heartbeat=period,efficient=efficient)
                self.assertTrue(next(stream).startswith(b'data: '))
                for _ in range(360//period):
                    self.assertEqual(next(stream),b': alive\n\n')
                self.assertEqual(clock.call_count,73)
    def test_credits_do_not_confuse_buckets_or_export_account_data(self):
        base={'rateLimits':{'credits':{'balance':'123.456','hasCredits':True}},
              'rateLimitResetCredits':{'availableCount':0}, 'accountId':'private'}
        self.assertEqual(balance(base),{'balance':'123.456'})
        base['rateLimitsByLimitId']={'codex':{'credits':{'balance':'0.00','hasCredits':False}}}
        self.assertEqual(balance(base),{'balance':'0.00'})
        self.assertEqual(balance({'rateLimits':{'credits':{'unlimited':True,'balance':'0'}}}),
                         {'unlimited':True})
        for invalid in [None,'','NaN','1e500','private',-1]:
            self.assertEqual(balance({'rateLimits':{'credits':{'balance':invalid}}}),{})
        self.assertEqual(balance({'rateLimitResetCredits':{'availableCount':9}}),{})
        self.assertEqual(balance({'rateLimits':{'limitId':'other','credits':{'balance':'42'}}}),{})

    def test_shared_credit_cache_manual_refresh_and_failure(self):
        cache=CreditCache()
        with patch('credits.read_codex',side_effect=[{'balance':'123'},{'balance':'121'},
                                                    OSError(),OSError(),{'balance':'100'}]) as read:
            with patch('credits.time.monotonic',side_effect=[0,5,9,10,69,70,611,675]):
                self.assertEqual(cache.read(),{'balance':'123'})
                self.assertEqual(cache.read(),{'balance':'123'})
                self.assertEqual(cache.read(refresh=True),{'balance':'123'})
                self.assertEqual(cache.read(refresh=True),{'balance':'121'})
                self.assertEqual(cache.read(),{'balance':'121'})
                self.assertEqual(cache.read(),{'balance':'121','stale':True})
                self.assertEqual(cache.read(),{})
                self.assertEqual(cache.read(),{'balance':'100'})
                self.assertEqual(read.call_count,5)

    def test_dashboard_reuses_credit_read_without_exposing_limits_to_older_clients(self):
        now=int(dt.datetime.now().timestamp())
        result={'rateLimits':{'accountId':'private','credits':{'balance':'12.50'},
                'primary':{'usedPercent':3,'resetsAt':now+300,'windowDurationMins':300},
                'secondary':{'usedPercent':100,'resetsAt':now+7200,'windowDurationMins':10080}}}
        value=reading(result)
        expected=dict(kind='weekly',left=0,reset=now+7200)
        self.assertEqual(value,{'balance':'12.50','quota':expected})
        with patch('feed.snapshot',side_effect=lambda **kwargs:{}), patch('feed.CREDITS.read',return_value=value) as read, \
                patch('feed.dashboard_limits',side_effect=lambda:{}):
            self.assertEqual(widget_status(True,include_limits=True),
                             {'codexCredits':{'balance':'12.50'},'limits':{'codex':expected}})
            read.assert_called_once_with(False)
            self.assertEqual(widget_status(True),{'codexCredits':{'balance':'12.50'}})
            self.assertEqual(value['quota'],expected)
            value['stale']=True
            self.assertEqual(widget_status(True,include_limits=True)['limits'],{})
        result['rateLimits']['secondary']['resetsAt']=now-1
        self.assertEqual(reading(result),{'balance':'12.50'})

    def test_ordinary_clients_never_request_private_data(self):
        with patch('feed.snapshot',side_effect=lambda **kwargs:{}) as snap, patch('feed.CREDITS.read') as read, \
                patch('feed.dashboard_limits',return_value={}) as limits:
            self.assertEqual(widget_status(False),{})
            snap.assert_called_once_with(include_agent=False)
            read.assert_not_called()
            read.return_value={'balance':'100'}
            self.assertEqual(widget_status(True,True),{'codexCredits':{'balance':'100'}})
            snap.assert_called_with(include_agent=True)
            read.assert_called_once_with(False)
            limits.assert_not_called()
            self.assertEqual(widget_status(False,include_limits=True),{'limits':{}})
            limits.assert_called_once_with()

    def test_timeline_only_public_assistant_text_and_grouped_counts(self):
        db=sqlite3.connect(':memory:')
        self.addCleanup(db.close)
        db.row_factory=sqlite3.Row
        db.execute("""create table orchestration_v2_projection_turn_items(
                   thread_id,run_id,parent_item_id,ordinal,type,status,payload_json)""")
        def add(kind,text='private',phase=None,thread='t',run='r',parent=None,status='completed'):
            db.execute("""insert into orchestration_v2_projection_turn_items
                values(?,?,?,(select count(*) from orchestration_v2_projection_turn_items),?,?,?)""",
                (thread,run,parent,kind,status,json.dumps(dict(text=text,phase=phase,changes=['private','private']))))
        item={'id':'t','run_id':'r','title':'Example','model':'gpt-6'}
        for kind in ['user_message','reasoning','secret_request','link_request','error']:
            add(kind)
        add('assistant_message',phase='analysis')
        add('assistant_message',thread='other')
        add('assistant_message',run='older')
        add('assistant_message',parent='child')
        add('assistant_message','Here is the **change**.',phase='commentary')
        add('command_execution')
        add('command_execution')
        add('file_change')
        add('command_execution',status='running')
        add('assistant_message','[Done](private)',phase='final_answer',status='running')
        out=timeline(db,item,'Running','Editing')
        self.assertEqual(out['lines'],[{'text':'Here is the change.'},
            {'activity':'Ran 2 commands · 2 file changes'},{'text':'Done'}])
        self.assertNotIn('private',str(out))
        add('assistant_message','🍀'*45000+' last')
        out=timeline(db,item,'Completed','')
        self.assertTrue(out['lines'][-1]['text'].endswith(' last'))
        self.assertLess(len(encode(out)),25000)

if __name__=='__main__':
    unittest.main()
