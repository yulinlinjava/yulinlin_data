// Node.js 18+。文档导出及静态链接检查，不执行编译或测试。
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const docRoot = path.dirname(fileURLToPath(import.meta.url));
const root = path.dirname(docRoot);
const read = file => fs.readFileSync(path.join(root, file), 'utf8').replace(/\r\n/g, '\n');
const topics = JSON.parse(read('doc/topics.json'));
const output = 'doc/AI接入指南.md';
const slug = text => text.replace(/<[^>]+>/g, '').toLowerCase()
  .replace(/[^\p{L}\p{N}\p{M}_\-\s]/gu, '').replace(/\s/g, '-');
function parse(text) {
  let fence = false;
  const headings = [], links = [], ids = new Set(), seen = new Map();
  for (const [line, value] of text.split('\n').entries()) {
    if (/^\s*```/.test(value)) { fence = !fence; continue; }
    if (fence) continue;
    for (const m of value.matchAll(/<a\s+id="([^"]+)"/g)) ids.add(m[1]);
    const match = /^(#{1,6}) (.+)$/.exec(value);
    if (match) {
      const base = slug(match[2]), count = seen.get(base) || 0;
      seen.set(base, count + 1);
      const anchor = base + (count ? `-${count}` : '');
      ids.add(anchor);
      headings.push({line, anchor, level: match[1].length, title: match[2]});
    }
    for (const m of value.matchAll(/\[[^\]]*\]\(([^)]+)\)/g)) links.push({target:m[1].replace(/^<|>$/g,''),line:line+1});
  }
  return {headings, links, ids, fence};
}
const listed = topics.flatMap(t=>t.pages.map(p=>'doc/'+p.file));
if (new Set(listed).size !== listed.length) throw new Error('topics.json 存在重复页面');
const exported = topics.filter(t=>t.ai).flatMap(t=>t.pages.map(p=>'doc/'+p.file));
const included = new Set(exported);
const prefix = file => 'ai-' + file.replace(/^doc\//,'').replace(/\.md$/,'').replace(/\//g,'-');
const contents = new Map(listed.map(f=>[f,read(f)]));
const parsed = new Map([...contents].map(([f,t])=>[f,parse(t)]));
const outDir = 'doc/ai';
const aiTopics = topics.filter(t=>t.ai);
const corePages = aiTopics.flatMap(t=>t.pages.filter(p=>p.core).map(p=>'doc/'+p.file));
const coreSet = new Set(corePages);
const packOf = new Map();
for (const t of aiTopics) for (const p of t.pages) if (!p.core) packOf.set('doc/'+p.file, t.id);
const preamble = [
  '适用 JDK 25+、Spring Boot 4.1.x（基于 4.1.3 构建，Jackson 3）、制品 4.0；Boot 3.5.x 的项目请使用 3.x 分支的文档和制品。用于无法读取仓库、只能上传附件的场景；能读取仓库时先读 llms.txt，按任务读取小专题即可。',
  '代码片段不等于已完成编译或全部数据库集成验证。历史测试结果只代表原日期和环境，本次文档导出不编译、不运行测试。业务必须替换示例表、账号、地址和密钥。'
];
// 把一篇小专题转成 AI 合集中的正文；同一文件内的页面用锚点，其他合集用文件名加锚点。
function render(file, inPack) {
  const metadata = parsed.get(file);
  const byLine = new Map(metadata.headings.map(h=>[h.line,h]));
  let fence = false;
  const body = contents.get(file).split('\n').map((value,line)=>{
    if (/^\s*```/.test(value)) { fence = !fence; return value; }
    if (fence) return value;
    let transformed = value.replace(/<a\s+id="([^"]+)"><\/a>/g,(whole,id)=>`<a id="${prefix(file)}-${id}"></a>`);
    transformed = transformed.replace(/\[([^\]]*)\]\(([^)]+)\)/g,(whole,label,raw)=>{
      const link = raw.replace(/^<|>$/g,'');
      if (/^[a-z][\w+.-]*:/i.test(link)) return whole;
      const [pathname,anchor] = link.split('#');
      const target = pathname ? path.posix.normalize(path.posix.join(path.posix.dirname(file),decodeURI(pathname))) : file;
      const fragment = `${prefix(target)}${anchor?'-'+decodeURI(anchor):''}`;
      if (inPack(target)) return `[${label}](#${fragment})`;
      if (packOf.has(target)) return `[${label}](${packOf.get(target)}.md#${fragment})`;
      return `[${label}](${path.posix.relative(outDir,target)}${anchor?'#'+anchor:''})`;
    });
    const h = byLine.get(line);
    if (h) {
      transformed = `<a id="${prefix(file)}-${h.anchor}"></a>\n` +
        transformed.replace(/^#{1,6}/, '#'.repeat(Math.min(h.level+1,6)));
    }
    return transformed;
  }).join('\n');
  return `<a id="${prefix(file)}"></a>\n<!-- source: ${file} -->\n${body.trim()}`;
}
function pack(title, intro, files) {
  const inPack = target => coreSet.has(target) || files.includes(target);
  const all = [...corePages, ...files.filter(f=>!coreSet.has(f))];
  const header = [`# ${title}`, '> 自动生成，不要手工编辑；正文来源为 doc/ 下的小专题，修改后运行 ./doc/build-ai-docs.ps1。', intro, ...preamble,
    '## 本文件目录\n\n' + all.map(f=>`- [${titleOf.get(f)}](#${prefix(f)})`).join('\n'),
    '其他主题在同一目录：' + aiTopics.filter(t=>t.pages.some(p=>!p.core)).map(t=>`[${t.title}](${t.id}.md)`).join('、') + '。'];
  const parts = [header.join('\n\n')];
  for (const file of all) parts.push(render(file, inPack));
  return parts.join('\n\n---\n\n') + '\n';
}
const titleOf = new Map(topics.flatMap(t=>t.pages.map(p=>['doc/'+p.file, p.title])));
const outputs = new Map();
outputs.set(`${outDir}/core.md`, pack('yulinlin-data AI 指南：核心规则',
  '所有主题合集都已包含本文件的内容；只需要核心规则和模块选择时单独使用本文件。', []));
for (const t of aiTopics) {
  const files = t.pages.filter(p=>!p.core).map(p=>'doc/'+p.file);
  if (!files.length) continue;
  outputs.set(`${outDir}/${t.id}.md`, pack(`yulinlin-data AI 指南：${t.title}`,
    `本文件包含核心规则和「${t.title}」主题。任务涉及多个主题时，同时上传对应的几个文件。`, files));
}
const size = text => `约 ${Math.max(1, Math.round(text.length / 1000))} 千字符`;
outputs.set(output, [
  '# yulinlin-data AI 接入指南',
  '> 自动生成，不要手工编辑。',
  '给无法读取仓库的 AI 使用：按任务从 `doc/ai/` 目录选择主题文件上传。每个主题文件都自带核心规则（AI 使用规则、模块选择），不需要额外上传；任务跨多个主题时同时上传几个文件。能读取仓库的 AI 直接读 [llms.txt](../llms.txt)。',
  '没有包含全部主题的单个文件：合在一起会超过多数模型能有效使用的上下文长度。',
  '| 文件 | 内容 | 大小 |\n| --- | --- | --- |\n' + [...outputs].filter(([f])=>f!==output).map(([f,text])=>{
    const id = path.posix.basename(f,'.md');
    const topic = aiTopics.find(t=>t.id===id);
    const pages = topic ? topic.pages.filter(p=>!p.core).map(p=>p.title).join('、') : 'AI 使用规则、模块选择';
    return `| [${path.posix.basename(f)}](${path.posix.relative('doc',f)}) | ${topic?topic.title+'：':''}${pages} | ${size(text)} |`;
  }).join('\n')
].join('\n\n') + '\n');
if (process.argv.includes('--check')) {
  for (const [file, expected] of outputs) {
    if (!fs.existsSync(path.join(root,file)) || read(file)!==expected)
      throw new Error(`${file} 已过期，请运行 ./doc/build-ai-docs.ps1`);
  }
  const extra = fs.existsSync(path.join(root,outDir)) ? fs.readdirSync(path.join(root,outDir)).filter(n=>!outputs.has(`${outDir}/${n}`)) : [];
  if (extra.length) throw new Error(`${outDir} 中有过期文件：${extra.join('、')}，请运行 ./doc/build-ai-docs.ps1`);
} else {
  fs.mkdirSync(path.join(root,outDir),{recursive:true});
  for (const name of fs.readdirSync(path.join(root,outDir))) {
    if (name.endsWith('.md') && !outputs.has(`${outDir}/${name}`)) fs.rmSync(path.join(root,outDir,name));
  }
  for (const [file, text] of outputs) fs.writeFileSync(path.join(root,file),text);
}
function walk(dir) {
  return fs.readdirSync(path.join(root,dir),{withFileTypes:true}).flatMap(e=>{
    const file = `${dir}/${e.name}`;
    if (e.isDirectory()) return ['target','node_modules','.git'].includes(e.name)?[]:walk(file);
    return e.name.endsWith('.md')?[file]:[];
  });
}
const docs = walk('doc');
for (const file of docs.filter(f=>/^doc\/[^/]+\/[^/]+\.md$/.test(f) && !f.endsWith('/README.md') && !f.startsWith(outDir+'/'))) {
  if (!listed.includes(file)) throw new Error(`小专题未登记：${file}`);
}
const files = ['README.md','llms.txt',...docs.filter(f=>!f.startsWith(outDir+'/') && f!==output),...walk('admin'),...outputs.keys()];
const errors = [];
for (const file of files) {
  const info = parse(read(file));
  if (info.fence) errors.push(`${file}: 代码围栏未闭合`);
  for (const {target, line} of info.links) {
    if (/^[a-z][\w+.-]*:/i.test(target)) continue;
    const [pathname,fragment] = target.split('#');
    const dest = pathname?path.posix.normalize(path.posix.join(path.posix.dirname(file),decodeURI(pathname))):file;
    if (!fs.existsSync(path.join(root,dest))) {
      errors.push(`${file}:${line}: 链接目标不存在 ${target}`); continue;
    }
    if (fragment && dest.endsWith('.md')) {
      if (!parsed.has(dest)) parsed.set(dest,parse(read(dest)));
      if (!parsed.get(dest).ids.has(decodeURI(fragment))) errors.push(`${file}:${line}: 章节不存在 ${target}`);
    }
  }
}
if (errors.length) throw new Error(errors.join('\n'));
console.log(`文档完成：${topics.length} 个主题，${listed.length} 篇小专题，${exported.length} 篇导出为 ${outputs.size - 1} 个 AI 主题文件；相对路径、章节锚点与代码围栏检查通过。未编译、未运行测试。`);
