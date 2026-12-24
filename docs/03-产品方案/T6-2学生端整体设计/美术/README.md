# 星火营地美术说明

## 定稿画面

[营地](../界面/01-camp.jpg)　[塔图](../界面/02-tower.jpg)　[教室对话](../界面/03-event.jpg)　[护盾](../界面/04-battle.jpg)　[首领](../界面/08-boss.jpg)

沿用项目已有的灯光、石墙、羊皮纸和小骑士。识别房间依靠环境和对手。操作反馈由站姿、选中勾、文字和数值承担。避免在代码题周围放金属包边、浮动碎片、彩色宝石或整屏发光。

| 素材 | 来源和用法 |
|---|---|
| 塔门、地图、教室、营火、书店、塔顶 | 项目 `frontend/src/assets/game/backgrounds/generated/` 下的 6 张场景。地图只取原卷轴的纸面，用真实连线和按钮承载节点 |
| 昵称头像、持剑、施法、举盾 | 项目 `frontend/src/assets/game/characters/` 中的 `player-knight-*`。持剑与施法朝向对手，举盾使用原朝向。塔门与人物分别有文字入口 |
| [印章.png](印章.png) | 本轮内置生图模型生成，透明 1254 × 1254。4 × 4 等分。按透明度作单色遮罩，颜色跟随控件。切勿按固定整数像素切格，使用百分比定位 |
| [守关者.png](守关者.png) | 本轮内置生图模型生成，透明 2172 × 724。左起书页精灵、守书鸮、序列守卫，每格 724 × 724。引用图集宽度 300%，位置 0%、50%、100%。普通战可悬空，精英与首领落在地板上 |

**图标按行排列**

| 第 1 列 | 第 2 列 | 第 3 列 | 第 4 列 |
|---|---|---|---|
| 营地 | 知识地图 | 课程任务 | 资源中心 |
| 错题本 | 成长档案 | 背包 | 战斗 |
| 生命 | 金币 | 护盾 | 休息 |
| 书商 | 未开放 | 首领 | 精英与建议 |

所有新美术使用生图模型。已有角色直接复用。关卡连线、雷达、血条和按钮选中态随数据变化，由程序渲染。文字保留为 HTML，便于调整课程和字号。原图没有嵌入题干、按钮和数值。

## 生成提示词与复用约束

以下保留本轮生成的关键提示词，便于补同类素材。守关者使用仓库 `player-knight-casting.png` 作比例与线条参考。生成结果已经选定，交接时直接使用本目录的 PNG。

**守关者**

> 3:1 宽幅横向的透明游戏小怪 PNG 精灵图集。只放一排三只独立完整的小怪。等宽三列，中心分别在 16.7%、50%、83.3%，朝画面左侧。参考已有小骑士的 Q 版比例、清爽赛璐璐上色和描线，不画主角。温暖、安静，深棕轮廓线，大块简洁明暗。左边是有书页翅膀的红棕小魔法书，眼睛从书页间探出。中间是站在两本旧书上，戴黄铜圆眼镜，一只短翅膀指向左侧提问的栗棕奶白猫头鹰老师。右边是古代图书馆守门骑士，封闭钢盔、暗红盔缨、深红盾、剑尖朝下。三者可在 200 像素宽时辨认。透明列间留白，完整不裁切。不要贴纸边框、特效、星星、浮尘、额外场景、投影、格线、文本或水印。

**印章**

> One square transparent canvas, 4 columns by 4 rows of exactly 16 separate one-ink pictograms. Centers at 12.5%, 37.5%, 62.5%, 87.5% of width and height. Generous empty margin within each cell. Legible at 28px. Restrained medieval tower RPG. Single flat pale ivory ink, bold carved silhouettes with clear inset cutouts, like woodcut stamps. Row 1: cottage, folded trail map, sealed quest scroll, open textbook. Row 2: closed journal with quill, ascending bar chart, backpack, crossed swords. Row 3: heart, round coin with diamond cutout, heraldic kite shield, campfire. Row 4: shop stand, padlock, rook tower, stern owl face. No background, borders, text, gradients, tiny details, glow or shadows.

[素材索引](../样机源码/art.json)与[构建脚本](../样机源码/build.cjs)给出完整来源。首轮产生的星空海报、浮岛和金饰彩色图标不进入本版构建。
