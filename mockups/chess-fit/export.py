# تصدير طقم القطع المعتمد لملفات التطبيقين (أندرويد وآيفون)
import json, pieces as P
json.dump({f'chess_{c}{k.lower()}': P.svg(c+k,0,0,288) for c in 'wb' for k in 'KQRBNP'}, open('/tmp/claude-0/s/692259054308/scratchpad/pieces.json','w'))
