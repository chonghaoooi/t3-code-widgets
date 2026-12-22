"""Fixture tests deliberately avoid reading real messages or project contents."""
import datetime as dt
from pathlib import Path
import sqlite3
import tempfile
import unittest
from feed import snapshot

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
            """)
            now=dt.datetime.now(dt.timezone.utc).isoformat()
            db.execute("insert into orchestration_v2_projection_runs values('1','completed',?,1)",(now,))
            db.commit()
            db.close()
            status=snapshot(path)
            self.assertEqual(status['week'],[0,0,0,0,0,0,1])
            self.assertEqual(status['counts'],dict(running=1,inbox=2,recent=4))
            self.assertEqual([x['state'] for x in status['inbox']],['Approval','Question'])
            self.assertEqual(status['running'][0]['state'],'Running')
            self.assertEqual(len(status['recent']),3)
            self.assertEqual(set(status['recent'][0]),{'id','title','project','state','changed'})
if __name__=='__main__':
    unittest.main()
