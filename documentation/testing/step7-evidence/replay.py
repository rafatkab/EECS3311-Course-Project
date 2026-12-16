"""Replay unchanged original Inputs locally through the supplied preflight runner."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
from datetime import datetime, timezone

root = Path(__file__).resolve().parents[3]
out = root / 'course-demo/results/step7'
image = subprocess.check_output(['docker','image','inspect','java-agent-eval:step7','--format','{{.Id}}'],text=True).strip()
manifest = {'started_at':datetime.now(timezone.utc).isoformat(), 'image_id':image,
            'model':'qwen2.5:1.5b', 'evaluation_mode':'chat', 'hosted_judge':False,
            'source_commit':subprocess.check_output(['git','rev-parse','HEAD'],cwd=root,text=True).strip(),
            'uncommitted_changes':True, 'replays':[]}
for n in (3,4,5):
    original = root / f'documentation/testing/kuma-cases/case-{n:02}'
    case_path = next(original.glob('*-case.json'))
    artifact = json.loads(case_path.read_text(encoding='utf-8'))
    prompts = [s['prompt'] for s in artifact['case']['steps']]
    folder = out / f'replay-case-{n:02}'
    folder.mkdir(exist_ok=False)
    (folder/'inputs.json').write_text(json.dumps(prompts,indent=2),encoding='utf-8')
    env = dict(os.environ,PREFLIGHT_INPUTS=json.dumps(prompts))
    for key in ('KUMA_API_KEY','PREFLIGHT_MOCK_MODEL','PREFLIGHT_EXPECTED'):
        env.pop(key,None)
    command = ['docker','run','--rm','--network','container:study-planner-ollama',
               '-e','PREFLIGHT_INPUTS','-e','EVAL_MODE=chat',
               '-e','STUDY_AI_BASE_URL=http://127.0.0.1:11434/v1',
               '-e','STUDY_AI_MODEL=qwen2.5:1.5b','--mount',f'type=bind,source={folder},target=/results',
               image,'python','preflight.py']
    print(f'Local replay Case {n:02}: starting 3 original Inputs',flush=True)
    with (folder/'runner.log').open('wb') as log:
        try:
            code = subprocess.run(command,env=env,cwd=root,stdout=log,stderr=subprocess.STDOUT,timeout=480).returncode
        except subprocess.TimeoutExpired:
            code = 'timeout'
    manifest['replays'].append({'original_case':n,'original_run_id':case_path.name.removesuffix('-case.json'),
                                'case_sha256':hashlib.sha256(case_path.read_bytes()).hexdigest(),
                                'input_count':len(prompts),'exit_code':code,'folder':folder.relative_to(root).as_posix()})
    (out/'replay-index.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
    print(f'Local replay Case {n:02}: exit {code}',flush=True)
