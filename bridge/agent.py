"""A bounded timeline of public assistant messages and activity counts."""
from collections import Counter
import json
import re

# Never select reasoning, tool arguments, results, file contents or user text.
# A message item already carries the rendered assistant text, even while streaming.
TIMELINE = """
SELECT type, status,
    CASE WHEN type='assistant_message' AND json_valid(payload_json)
        AND COALESCE(json_extract(payload_json,'$.phase'),'') IN ('','commentary','final_answer')
        AND json_type(payload_json,'$.text')='text'
        THEN substr(json_extract(payload_json,'$.text'),-24576) END AS message,
    CASE WHEN type='file_change' AND json_valid(payload_json)
        THEN max(1,coalesce(json_array_length(payload_json,'$.changes'),1)) ELSE 1 END AS n
FROM orchestration_v2_projection_turn_items
WHERE thread_id=? AND run_id=? AND parent_item_id IS NULL
    AND type IN ('assistant_message','command_execution','file_change','dynamic_tool','web_search','subagent')
ORDER BY ordinal DESC LIMIT 512
"""
KINDS = {'command_execution': ('command', 'commands'), 'file_change': ('file change', 'file changes'),
         'web_search': ('search', 'searches'), 'dynamic_tool': ('tool call', 'tool calls'),
         'subagent': ('agent', 'agents')}


def summary(counts):
    parts = []
    for kind, labels in KINDS.items():
        n = counts[kind]
        if n:
            verb = 'Ran ' if kind == 'command_execution' else ''
            parts.append(f'{verb}{n} {labels[int(n!=1)]}')
    return ' · '.join(parts)


def updates(db, thread, run):
    counts = Counter()
    for row in db.execute(TIMELINE, (thread, run)):
        if row['type'] != 'assistant_message':
            if row['status'] == 'completed':
                counts[row['type']] += row['n']
            continue
        message = (row['message'] or '').strip()
        if not message:
            continue
        if counts:
            yield {'activity': summary(counts)}
            counts.clear()
        # Keep readable link labels without exposing long attachment paths or URLs.
        message = re.sub(r'!?\[([^\]\n]{1,500})\]\([^\n)]*\)', r'\1', message)
        yield {'text': message.replace('**', '')}
    if counts:
        yield {'activity': summary(counts)}


def timeline(db, item, state, phase):
    # Work backwards so the newest lines survive even a long run. The rest
    # of the 64 KiB event is reserved for the other widgets.
    left = 24576
    lines = []
    for line in updates(db, item['id'], item['run_id']):
        size = len(json.dumps(line, ensure_ascii=False).encode()) + 1
        if size > left or len(lines) >= 80:
            if 'text' in line and left > 180:
                text = line['text']
                while len(json.dumps(text, ensure_ascii=False).encode()) > left - 32:
                    text = text[max(1, len(text)//8):]
                lines.append({'text': '…' + text})
            lines.append({'activity': 'Earlier updates in T3 Code ↗'})
            break
        left -= size
        lines.append(line)
    return {'id': item['id'], 'title': ' '.join(item['title'].split()) or 'Untitled',
            'model': item['model'] or '', 'state': state, 'phase': phase,
            'lines': lines[::-1]}
