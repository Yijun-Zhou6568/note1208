from pathlib import Path
import subprocess,difflib,ast,csv,json,hashlib,re,collections
ROOT=Path(__file__).resolve().parents[3];OUT=Path(__file__).resolve().parent/'全组统计';OUT.mkdir(exist_ok=True)
g=lambda *a:subprocess.check_output(['git','-C',str(ROOT),*a])
def scan(text):
    state = 'code'
    quote = ''
    comments, codes, rows = [], [], []
    i = 0
    while i < len(text):
        c = text[i]
        pair = text[i:i+2]
        if c == '\n':
            rows.append((bool(''.join(comments).strip('/* \t\r')), bool(''.join(codes).strip()), ''.join(codes)))
            comments, codes = [], []
            if state == 'line':
                state = 'code'
            i += 1
            continue
        if state == 'code':
            if pair in ('//', '/*'):
                state = 'line' if pair == '//' else 'block'
                comments.append(pair)
                i += 2
                continue
            codes.append(c)
            if ord(c) in (34, 39):
                state, quote = 'string', c
        elif state == 'string':
            codes.append(c)
            if ord(c) == 92 and i+1 < len(text):
                i += 1
                codes.append(text[i])
            elif c == quote:
                state = 'code'
        else:
            comments.append(c)
            if state == 'block' and pair == '*/':
                comments.append('/')
                i += 1
                state = 'code'
        i += 1
    if comments or codes:
        rows.append((bool(''.join(comments).strip('/* \t\r')), bool(''.join(codes).strip()), ''.join(codes)))
    return rows
base='81a66024fe48eaa2206b854430856fe3875ff3ba';head=g('rev-parse','HEAD').decode().strip();develop=g('rev-parse','origin/develop').decode().strip()
oldpaths=g('ls-tree','-rz','--name-only',base).decode().split(chr(0));paths=sorted(set([p for p in oldpaths if p.startswith(('src/','res/','app/')) and p.endswith(('.java','.xml','.gradle'))]+[p.relative_to(ROOT).as_posix() for folder in ['src','res','app/src'] for p in (ROOT/folder).rglob('*') if p.is_file() and p.suffix in ['.java','.xml']]+['app/build.gradle']))
rows=[];hashes=[];packs=collections.defaultdict(lambda:collections.Counter());scope_rows=[]
for path in paths:
 p=ROOT/path;old=g('show',base+':'+path).decode('utf8') if path in oldpaths else '';new=p.read_text(encoding='utf8') if p.exists() else '';a,b=old.splitlines(),new.splitlines();ops=difflib.SequenceMatcher(None,a,b,autojunk=False).get_opcodes();added=sum(l-k for tag,i,j,k,l in ops if tag in ['insert','replace']);removed=sum(j-i for tag,i,j,k,l in ops if tag in ['delete','replace']);kind='业务Java' if path.startswith('src/') and path.endswith('.java') else '测试源码' if path.startswith('app/src/') else '界面资源' if path.startswith('res/') else '构建配置';ca=cr=codea=coder=0;covered=set()
 if path.endswith('.java'):
  ar,br=scan(old),scan(new)
  for tag,i,j,k,l in ops:
   if tag in ['insert','replace']:ca+=sum(x[0] for x in br[k:l])
   if tag in ['delete','replace']:cr+=sum(x[0] for x in ar[i:j])
  ac=[x[2].strip() for x in ar if x[1]];bc=[x[2].strip() for x in br if x[1]]
  for tag,i,j,k,l in difflib.SequenceMatcher(None,ac,bc,autojunk=False).get_opcodes():
   if tag in ['insert','replace']:codea+=l-k
   if tag in ['delete','replace']:coder+=j-i
  # Adjacent Chinese documentation scopes, no expansion of class summaries.
  pending=False
  for i,(comment,hascode,code) in enumerate(br):
   if not hascode:
    if comment and re.search('[一-鿿]',b[i]):pending=True
    continue
   if code.strip().startswith('@'):continue
   st=code.strip();method=pending and '(' in st and '=' not in st and re.match(r'(public|private|protected|static|synchronized|void|boolean|int|long|String)\b',st) and not re.search(r'\b(class|interface|if|for|while|switch)\b',st)
   field=pending and re.match(r'(public|private|protected)\s+',st) and '(' not in st.split('=')[0] and not re.search(r'\b(class|interface)\b',st)
   if method or field:
    depth=0;opened=False
    for j in range(i,len(br)):
     clean=re.sub(r'"(?:\\.|[^"\\])*"', '""',br[j][2]);depth+=clean.count('{')-clean.count('}');opened=opened or '{' in clean
     if (method and opened and depth==0) or (field and ';' in clean):
      indices={k for k in range(i,j+1) if br[k][1]};covered|=indices;scope_rows.append([path,i+1,j+1,'方法' if method else '字段',len(indices),st]);break
   pending=False
 if kind=='业务Java':
  pack=path.rsplit('/',1)[0].replace('src/','').replace('/','.');packs[pack].update(files=bool(new),physical=len(b),code=sum(x[1] for x in scan(new)),comments_added=ca,comments_removed=cr,scope=len(covered))
 if added or removed:rows.append([kind,path,'新增' if not old else '删除' if not new else '修改',len(a),len(b),added,removed,ca,cr,codea,coder,len(covered)])
 if new:hashes.append([path,hashlib.sha256(new.replace('\r\n','\n').encode()).hexdigest()])
def csvout(name,header,data):
 with (OUT/name).open('w',encoding='utf-8-sig',newline='') as f:w=csv.writer(f);w.writerow(header);w.writerows(data)
csvout('全组逐文件统计.csv',['类别','文件','状态','原始物理行','当前物理行','新增物理行','删除物理行','增加或改写注释文字行','删除或替换注释文字行','去注释代码新增行','去注释代码删除行','相邻中文注释解释代码行'],rows)
csvout('当前源码SHA256.csv',['文件','SHA256（UTF8统一LF）'],hashes)
csvout('注释解释范围.csv',['文件','起始行','结束行','范围类型','非空代码行','声明'],scope_rows)
csvout('全组包统计.csv',['包','Java文件数','当前物理行','非空代码行','增加改写注释文字行','删除替换注释文字行','相邻中文注释解释代码行'],[[k,*[v[x] for x in ['files','physical','code','comments_added','comments_removed','scope']]] for k,v in sorted(packs.items())])
totals={}
for kind in ['业务Java','界面资源','测试源码','构建配置']:
 rs=[r for r in rows if r[0]==kind];totals[kind]=dict(files=len(rs),added=sum(x[5] for x in rs),removed=sum(x[6] for x in rs),comment_add=sum(x[7] for x in rs),comment_remove=sum(x[8] for x in rs),code_add=sum(x[9] for x in rs),code_remove=sum(x[10] for x in rs))
summary={'baseline':base,'local_head':head,'remote_develop':develop,'packages':dict(packs),'totals':totals,'scope':sum(x['scope'] for x in packs.values()),'business_files':sum(x['files'] for x in packs.values())};(OUT/'统计摘要.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps(summary,ensure_ascii=False,indent=2))
