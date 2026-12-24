// 在仓库任意目录用 Node 执行本文件。只生成设计目录内的离线样机。
const fs = require('node:fs');
const path = require('node:path');
const base = path.resolve(__dirname, '..');
const game = path.resolve(base, '../../../frontend/src/assets/game');
const read = file => fs.readFileSync(path.join(__dirname, file), 'utf8').replace(/\r\n/g, '\n');
const art = JSON.parse(read('art.json'));
const images = {};
for (const [key, file] of Object.entries(art)) {
  const src = path.join(file.startsWith('美术/') ? base : game, file);
  images[key] = fs.readFileSync(src).toString('base64');
}
const js = read('demo.js').replace('INLINE_ASSETS', () => JSON.stringify(images));
new Function(js); // 写入前检查脚本语法，不运行应用。
const html = `<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark">
<title>星火营地 · Python 程序设计 | 离线交互样机</title>
<style>
${read('demo.css')}</style>
</head>
<body>
<div id="world" aria-hidden="true"></div>
<main id="app"></main>
<div role="status" class="toast" id="toast"></div>
<script>
${js}</script>
</body>
</html>\n`;
fs.writeFileSync(path.join(base, '星火营地.html'), html);
console.log(`已内嵌 ${Object.keys(images).length} 张图片，文件共 ${Buffer.byteLength(html)} 字节`);
