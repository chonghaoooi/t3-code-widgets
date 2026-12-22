"""Fixture tests deliberately avoid reading real messages or project contents."""
import datetime as dt
from pathlib import Path
import sqlite3
import tempfile
import unittest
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
            """)
            now=dt.datetime.now(dt.timezone.utc).isoformat()
            db.execute("insert into orchestration_v2_projection_runs values('1','completed',?,1,'1-1',datetime(?,'-2 minutes'),'{}')",(now,now))
            db.execute("insert into orchestration_v2_projection_runs values('1','failed',?,2,'1-2',?,'{}')",(now,now))
            db.commit()
            db.close()
            status=snapshot(path)
            self.assertEqual(status['week'],[0,0,0,0,0,0,1])
            self.assertEqual(status['counts'],dict(running=1,inbox=2,recent=4))
            self.assertEqual([x['state'] for x in status['inbox']],['Approval','Question'])
            self.assertEqual(status['running'][0]['state'],'Running')
            self.assertEqual(len(status['recent']),3)
            self.assertEqual(status['failedToday'],1)
            self.assertAlmostEqual(status['medianSeconds'],120,delta=1)
            self.assertEqual(status['models'],[{'model':'Default','runs':1}])
            self.assertEqual(status['running'][0]['model'],'gpt-6.3-astra')
            self.assertEqual(status['running'][0]['tools'],2)
            self.assertEqual(status['running'][0]['phase'],'Terminal')
            self.assertEqual(status['inbox'][0]['waiting'],'1')
            self.assertNotIn('private',str(status))
            self.assertNotIn('run_id',str(status))

    def test_stream(self):
        values=iter([{'a':1},{'a':1},{'a':2}])
        stream=changes(lambda:next(values),interval=0,heartbeat=0)
        self.assertEqual(next(stream),b'data: {"a":1}\n\n')
        self.assertEqual(next(stream),b': alive\n\n')
        self.assertEqual(next(stream),b'data: {"a":2}\n\n')
if __name__=='__main__':
    unittest.main()
