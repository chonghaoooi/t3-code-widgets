"""Fixture tests deliberately avoid reading real messages or project contents."""
import datetime as dt
from pathlib import Path
import sqlite3
import tempfile
import unittest
from unittest.mock import patch
from feed import snapshot, changes

class FeedTest(unittest.TestCase):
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
                insert into orchestration_v2_projection_turn_items values
                  ('new3','secret_request','waiting','{}','new3','1'),
                  ('new4','secret_request','waiting','{}','new4','1'),
                  ('new5','link_request','waiting','{}','new5','1'),
                  ('new6','link_request','waiting','{}','new6','1');
                insert into orchestration_v2_projection_messages values('new6','user','2','{"createdBy":"user"}');
                """)
            self.assertEqual([x['state'] for x in snapshot(path)['recentThreads']],
                             ['Approval','Approval','Approval','Question','Interrupted','Question','Rolled back','Idle'])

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
if __name__=='__main__':
    unittest.main()
