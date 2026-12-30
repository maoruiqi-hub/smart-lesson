"""Generate three original, silent classroom recordings with ffmpeg on Windows."""
from pathlib import Path
import subprocess,sys
out=Path('backend/target/task05/uploads').resolve()
out.mkdir(parents=True,exist_ok=True)
lessons=[
 (105,'函数与返回值',['def total(values):','    return sum(values)','scores = [72, 83, 94]','result = total(scores)','print(result)   # 249']),
 (60,'遍历与循环',['scores = [72, 83, 94]','for score in scores:','    if score >= 80:','        print(score)',' # 83, 94']),
 (15,'列表切片',['scores = [72, 83, 94]','print(scores[0])   # 72','print(scores[1:])',' # [83, 94]','print(scores[-1])  # 94'])]
for number,(duration,title,code) in enumerate(lessons):
    filters=['drawbox=x=0:y=0:w=16:h=540:color=0x18bbab:t=fill']
    def line(s,y,size,color,when=0,font='msyh.ttc'):
        name='text'+str(y)+'.txt'
        (out.parent/name).write_text(s,encoding='utf-8')
        filters.append(f"drawtext=fontfile='C\\:/Windows/Fonts/{font}':textfile={name}:expansion=none:x=64:y={y}:fontsize={size}:fontcolor={color}:enable='gte(t,{when})'")
    line('Python 编程与数据分析基础    /    课堂示例',43,23,'0x84dcd1')
    line(title,98,43,'white')
    for i,s in enumerate(code):line(s,193+56*i,32,'0xf3cca1' if i in (0,3) else '0xf0f8fd',duration*i/6,'consola.ttf')
    filters.append(f"drawbox=x=64:y=495:w=830:h=4:color=0x466574:t=fill")
    filters.append(f"drawbox=x=64:y=494:w=830:h=6:color=0x65ded0:t=fill:enable='gte(t,{duration-1})'")
    subprocess.run([sys.argv[1],'-v','error','-y','-f','lavfi','-i',f'color=c=0x142f40:s=960x540:r=10:d={duration}','-vf',','.join(filters),'-c:v','libx264','-pix_fmt','yuv420p','-movflags','+faststart','-an',str(out/f'py{number}.mp4')],cwd=out.parent,check=True)
