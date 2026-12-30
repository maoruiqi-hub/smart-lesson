"""Render a self-contained, read-only map of the actual portable DSL graphs."""
import json
import yaml
if __package__:
    from .build import OUT, NAMES
else:
    from build import OUT, NAMES


def snapshot(name):
    doc = yaml.safe_load((OUT / (name + ".yml")).read_text(encoding="utf-8"))
    graph = doc["workflow"]["graph"]
    nodes = {n["id"]: n["data"] for n in graph["nodes"]}
    ids = list(nodes)
    def details(n):
        kind = n["type"]
        if kind == "start":
            return "输入变量\n" + ("\n".join(v["variable"] for v in n["variables"]) or "sys.query")
        if kind == "code":
            return n["code"]
        if kind == "http-request":
            return "POST " + n["url"] + "\n\n从 Dify Secret 环境变量读取凭据。\n启用 TLS 校验，关闭节点重试。"
        if kind == "if-else":
            return "ready = yes 时继续。\n材料缺失时直接进入人工复核分支。"
        return "输出 result，交给课程后端再次校验。" if kind == "end" else "通过 Dify 聊天接口返回回答。"
    return dict(name=doc["app"]["name"], file=name + ".yml", nodes=[
        dict(title=n["title"], kind=n["type"], details=details(n)) for n in nodes.values()],
        edges=[[ids.index(e["source"]), ids.index(e["target"]), e["sourceHandle"]] for e in graph["edges"]])


HTML = r"""<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>文枢 · Python 课程工作流</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#f4f6fb;color:#152750;font:15px/1.6 "Microsoft YaHei",sans-serif}
main{max-width:1400px;margin:auto;padding:30px clamp(15px,4vw,56px)}header,nav,.toolbar{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
header{justify-content:space-between}h1{font-size:24px;margin:0}header span{color:#586784}header b{color:#345fe4}
nav{margin:24px 0 14px;gap:5px}button,a{color:#425477;font:inherit;cursor:pointer;border:none;border-radius:7px;background:transparent;padding:8px 13px}
button:hover,a:hover{background:#e8eeff}button.selected{color:white;background:#345fe4}button:focus-visible,a:focus-visible{outline:3px solid #fbac44}
article{background:white;border-radius:14px;overflow:hidden;border:1px solid #dfe5ef}
.toolbar{padding:15px 20px;border-bottom:1px solid #e3e8f2}.toolbar b{margin-right:auto}.toolbar a{color:#2955d9}
#map{display:flex;flex-direction:column;gap:19px;padding:27px;overflow:auto;background:radial-gradient(#dae3f1 1px,transparent 1.3px) 0 0/19px 19px}
.lane{display:flex;flex-wrap:wrap;gap:8px;align-items:center}.node{flex:0 0 auto;text-align:left;display:grid;gap:3px;color:#1a2d52;background:white;border:1px solid #dae2f0;box-shadow:0 3px 6px #243e6710;max-width:100%;padding:12px 15px;font-size:15px;font-weight:600}
.node span{font-size:13px;color:#4563a4;font-weight:500}.node.api{background:#f4efff;border-color:#cec3ff}.node.api span{color:#6943ba}.node.chosen{outline:2px solid #345fe4}
em{font:22px/1 sans-serif;color:#6a7c9c}.label{width:100%;font-size:14px;font-weight:600;color:#3b5592}.lane:last-child .label{color:#8f5913}
section{border-top:1px solid #dfe5ef;padding:19px 24px}h2{margin:0 0 12px;font-size:17px}pre{margin:0;max-height:295px;overflow:auto;background:#f5f7fc;border-radius:8px;padding:16px;font:14px/1.7 Consolas,monospace;white-space:pre-wrap;overflow-wrap:anywhere}
@media(max-width:600px){.lane{flex-direction:column;align-items:stretch;gap:6px}em{text-align:center;transform:rotate(90deg)}#map{padding:16px}}
</style>
<main><header><h1><b>文枢</b>　Python 课程工作流</h1><span>DSL 离线预览 · 不调用模型</span></header>
<nav aria-label="选择流程"></nav>
<article><div class="toolbar"><b id="name"></b><a id="file" download>下载 DSL</a><a href="http://localhost/apps" target="_blank" rel="noopener">打开本机 Dify ↗</a></div>
<div id="map"></div><section><h2></h2><pre></pre></section></article></main>
<script>
const apps=DATA_HERE, $=sel=>document.querySelector(sel)
const labels={start:'开始',code:'Python 代码','if-else':'条件分支','http-request':'HTTP 请求',end:'结束',answer:'直接回复'}
function element(tag,cls,txt,parent){
 const e=document.createElement(tag);e.className=cls;e.textContent=txt;parent.append(e);return e
}
function render(app,tab){
 document.querySelectorAll('nav button').forEach(b=>{b.classList.toggle('selected',b===tab);b.setAttribute('aria-pressed',b===tab)})
 $('#name').textContent=app.name+'　'+app.nodes.length+' 个节点'
 $('#file').href=app.file
 const map=$('#map');map.replaceChildren()
 function lane(index,label=''){
  const row=element('div','lane','',map)
  if(label)element('div','label',label,row)
  while(true){
   const n=app.nodes[index]
   const btn=element('button','node'+(n.kind==='http-request'?' api':''),'',row)
   element('span','',labels[n.kind],btn)
   btn.append(n.title)
   btn.onclick=()=>{map.querySelectorAll('button').forEach(b=>b.classList.toggle('chosen',b===btn));$('h2').textContent=n.title;$('pre').textContent=n.details}
   const edges=app.edges.filter(e=>e[0]===index)
   if(edges.length===2){lane(edges.find(e=>e[2]==='true')[1],'材料完整');lane(edges.find(e=>e[2]==='false')[1],'材料不足');break}
   if(!edges.length)break
   element('em','','→',row);index=edges[0][1]
  }
 }
 lane(app.nodes.findIndex(n=>n.kind==='start'));map.querySelector('.api').click()
}
for(const app of apps){const b=element('button','',app.name.split(' · ')[1],$('nav'));b.onclick=()=>render(app,b)}
$('nav button').click()
</script></html>"""
if __name__ == "__main__":
    order = ["homework", "exam"] + [v for v in NAMES if v not in ("homework", "exam")]
    data = json.dumps([snapshot(name) for name in order], ensure_ascii=False).replace("<", r"\u003c")
    (OUT / "index.html").write_text(HTML.replace("DATA_HERE", data), encoding="utf-8")
