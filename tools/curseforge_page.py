"""Prints the README as the text for the CurseForge page. Usage: python3 tools/curseforge_page.py
CurseForge has no way to send it there, so paste it into the project's description, in Markdown mode.
Left out is what only makes sense on GitHub: the title, which the page already shows, and the GitHub downloads.
The pictures stay on GitHub, so a changed picture needs no new paste."""
import pathlib
import re

root = pathlib.Path(__file__).resolve().parent.parent
repo = 'https://github.com/jannispkz/shrink-beyond'
text = (root / 'README.md').read_text()


def swap(pattern, replacement, flags=re.S):
    global text
    text, found = re.subn(pattern, replacement, text, flags=flags)
    if not found:
        raise SystemExit(f'The README no longer has: {pattern}')


swap(r'^<div align="center">\n|^</div>\n', '', re.M)
swap(r'<img src="docs/icon\.png"[^>]*>\n', '')
swap(r'^# [^\n]+\n', '', re.M)
swap(r' \[Download the latest version\]\([^)]*\)', '')
swap(r'^2\. Put the \[latest version\]\([^)]*\) of the mod', '2. Put the mod', re.M)
swap(r'What changed in each version is in the \[changelog\]\(CHANGELOG\.md\)', 'What changed in each version is under Files')
swap(r'<img src="([^"]+)"[^>]*alt="([^"]*)">', r'![\2](\1)')
swap(r'\]\((?!https?:)(docs/[^)]+)\)', rf'](https://raw.githubusercontent.com/jannispkz/shrink-beyond/main/\1)')
swap(r'\]\((?!https?:)([^)]+)\)', rf']({repo}/blob/main/\1)')
print(re.sub(r'\n{3,}', '\n\n', text).strip())
