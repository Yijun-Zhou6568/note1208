"""Recompute C-only changes against develop base; exclude documents and build outputs."""
from pathlib import Path
import subprocess, difflib, csv
ROOT = Path(__file__).resolve().parents[3]
OUT = Path(__file__).resolve().parent
BASE = '28650ba658af806a8e014d610778e85317373edf'
def git(*args):
    return subprocess.check_output(['git', '-c', 'core.quotepath=false', *args], cwd=ROOT).decode('utf-8')
def comments(text):
    lines, state, escaped = set(), 'code', False
    for number, line in enumerate(text.splitlines(), 1):
        i = 0
        while i < len(line):
            c, pair = line[i], line[i:i+2]
            if state == 'block':
                if line.strip(): lines.add(number)
                if pair == '*/': state = 'code'; i += 2; continue
            elif state in ('string', 'char'):
                if escaped: escaped = False
                elif ord(c) == 92: escaped = True
                elif c == ('"' if state == 'string' else "'"): state = 'code'
            elif pair == '//': lines.add(number); break
            elif pair == '/*': state = 'block'; lines.add(number); i += 2; continue
            elif c == '"': state = 'string'
            elif c == "'": state = 'char'
            i += 1
    return lines
tracked = git('ls-tree','-r','--name-only',BASE).splitlines()
paths = sorted(set(tracked) | {p.relative_to(ROOT).as_posix() for folder in ['src','res','app/src'] for p in (ROOT/folder).rglob('*') if p.is_file()})
rows, comment_rows = [], []
for name in paths:
    p = ROOT/name
    if not p.is_file() or p.suffix not in ('.java','.xml','.gradle','.properties'): continue
    if name.startswith('doc/'): continue
    new = p.read_text(encoding='utf-8-sig')
    old = git('show',BASE+':'+name) if name in tracked else ''
    if new == old: continue
    added, removed, added_comments = 0, 0, 0
    old_lines, new_lines = old.splitlines(), new.splitlines()
    comment_set = comments(new) if p.suffix == '.java' else set()
    for tag,a,b,c,d in difflib.SequenceMatcher(None,old_lines,new_lines,autojunk=False).get_opcodes():
        if tag in ('insert','replace'):
            added += d-c; added_comments += len(comment_set.intersection(range(c+1,d+1)))
        if tag in ('delete','replace'): removed += b-a
    category = '测试' if name.startswith('app/src/androidTest') else '业务Java' if p.suffix=='.java' else '界面资源' if name.startswith('res/') else '构建配置'
    rows.append([name,category,added,removed])
    if p.suffix == '.java': comment_rows.append([name,category,added_comments])
for filename, header, data in [('代码统计.csv',['文件','类别','新增行','删除行'],rows),('注释统计.csv',['文件','类别','新增或改写注释所在行'],comment_rows)]:
    with (OUT/filename).open('w',newline='',encoding='utf-8-sig') as f:
        w=csv.writer(f); w.writerow(header); w.writerows(data)
groups={}
for _,cat,a,d in rows:
    groups.setdefault(cat,[0,0,0]); groups[cat][0]+=1; groups[cat][1]+=a; groups[cat][2]+=d
report=['# C 注释与代码量统计','',f'基线：{BASE}。当前工作区相对该基线，不将同步 develop 的配置算作 C 新增。','',
'运行：python doc/过程材料/C/统计材料.py。CSV 为 UTF-8 BOM。','',
'## 行数口径','',
'按 difflib 行差异统计新增和删除；替换记为删除旧行并新增新行。含空行，不称为有效代码行。文档、截图、PPT、构建产物和 IDE 文件不计入功能代码。','',
'| 类别 | 文件数 | 新增行 | 删除行 |','| --- | ---: | ---: | ---: |']
for cat,(count,a,d) in groups.items(): report.append(f'| {cat} | {count} | {a} | {d} |')
report += ['', '## 注释口径','',
'Java 词法扫描排除字符串/字符字面量中的注释标记；统计新增/替换区间含注释的物理行，块注释边界行计入，空白行不计。已有版权不算新增。测试与业务分开；数值不是被解释代码行数。','',
f'业务 Java 新增或改写注释行：{sum(r[2] for r in comment_rows if r[1]=="业务Java")}；测试 Java：{sum(r[2] for r in comment_rows if r[1]=="测试")}。','',
'被解释范围：NotesListActivity 查询和生命周期；NotesListAdapter 选择转换与 Cursor 切换；NoteItemData 行位置；DataUtils 批量删除；NoteSearchQuery 条件构造。类与方法说明存在重叠，未给出未经人工去重的覆盖代码行数。','',
'## 全组汇总状态','',
'分支阶段快照见[阶段验收](10-阶段验收与联调.md)和[小组注释阶段统计](小组注释阶段统计.csv)。合并后按原始版本重新比较，并人工核对重叠。','',
'## 文件清单','']
report += [f'- {r[0]}（{r[1]}，+{r[2]} / -{r[3]}）' for r in rows]
(OUT/'06-注释与代码量统计.md').write_text(chr(10).join(report)+chr(10),encoding='utf-8')
print(groups)
