#!/usr/bin/env python3
"""Restore exact Git dependencies omitted from GitHub/source ZIP exports."""
from pathlib import Path
import json,subprocess,tempfile,shutil
ROOT=Path(__file__).resolve().parents[1]
def git(*args):
    return subprocess.check_output(['git',*map(str,args)],text=True).strip()
def main():
    for item in json.loads((ROOT/'docs/pinned-submodules.json').read_text()):
        dest=ROOT/item['path'];commit=item['commit']
        if (dest/'.git').exists():
            actual=git('-C',dest,'rev-parse','HEAD')
            if actual != commit: raise SystemExit(f'{dest}: wrong commit {actual}; retain your edits and resolve manually')
            print('Verified',item['path'],commit,flush=True)
            continue
        if dest.exists() and any(p.name != '.gitkeep' for p in dest.iterdir()):
            raise SystemExit(f'{dest}: existing unversioned files; refusing to replace them')
        dest.parent.mkdir(parents=True,exist_ok=True)
        stage=Path(tempfile.mkdtemp(prefix='.axiom-fetch-',dir=dest.parent))
        try:
            git('init',stage)
            git('-C',stage,'remote','add','origin',item['url'])
            git('-C',stage,'fetch','--depth=1','origin',commit)
            git('-C',stage,'checkout','--detach','FETCH_HEAD')
            assert git('-C',stage,'rev-parse','HEAD') == commit
            git('-C',stage,'submodule','update','--init','--recursive')
            if dest.exists(): shutil.rmtree(dest)
            stage.rename(dest)
            print('Restored',item['path'],commit,flush=True)
        finally:
            if stage.exists(): shutil.rmtree(stage)
if __name__=='__main__': main()
