#!/usr/bin/env python3
"""Regression test for R4-NEW-04: backend/prepare.py must run cleanly on Windows without PYTHONUTF8=1."""
import os
import pathlib
import subprocess
import sys
import unittest


class PrepareUtf8Test(unittest.TestCase):
    def test_generate_succeeds_without_pythonutf8_env(self):
        root = pathlib.Path(__file__).resolve().parent.parent.parent
        env = dict(os.environ)
        env.pop('PYTHONUTF8', None)
        env.pop('PYTHONIOENCODING', None)
        result = subprocess.run(
            [sys.executable, str(root / 'backend' / 'prepare.py'), 'generate'],
            cwd=str(root),
            env=env,
            capture_output=True,
            text=True,
            encoding='utf-8',
            errors='replace',
        )
        self.assertEqual(
            0,
            result.returncode,
            f'prepare.py generate failed without PYTHONUTF8:\nSTDOUT:\n{result.stdout}\nSTDERR:\n{result.stderr}',
        )
        generated_photos = root / 'backend' / 'target' / 'domain-src' / 'com' / 'example' / 'grocergo' / 'ui' / 'common' / 'OrderPhotos.java'
        self.assertTrue(generated_photos.exists(), 'Generated OrderPhotos.java missing')
        content = generated_photos.read_text(encoding='utf-8')
        self.assertIn('// Ảnh đồng hồ cân', content)


if __name__ == '__main__':
    unittest.main(verbosity=2)
