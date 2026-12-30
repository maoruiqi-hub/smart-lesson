import {describe,it,expect} from 'vitest'
import {attachmentWarning as check,formatHint} from '../src/utils/attachmentCheck'
const bytes=(s:string)=>new TextEncoder().encode(s)
describe('附件预检',()=>{
  it('只提示明确的提交要求',()=>{
    expect(formatHint('代码.py','分析并提交 PDF 或 Word 文件。')).toContain('PDF 或 Word')
    expect(formatHint('实验.docx','提交 PDF 或 Word 文件。')).toBe('')
    expect(formatHint('代码.py','阅读 PDF 文件，给出代码。')).toBe('')
  })
  it('识别常见文档，提醒改后缀的文件',()=>{
    expect(check('答卷.PDF',bytes('%PDF-1.5'))).toBe('')
    expect(check('答卷.pdf',bytes('print(123)'))).toContain('格式')
    expect(check('文档.docx',bytes('PK'))).toBe('')
    expect(check('文档',bytes('PK'))).toContain('扩展名')
  })
  it('不执行脚本，也不回显敏感内容',()=>{
    expect(check('作业.py',bytes('print("中文")'))).toBe('')
    expect(check('作业.py',bytes('pd.read_csv("/Users/student/demo.csv")'))).toContain('路径')
    const msg=check('作业.py',bytes('password="dummy"'))
    expect(msg).toContain('凭据')
    expect(msg).not.toContain('dummy')
    expect(check('作业.py',bytes(' '))).toContain('没有可见内容')
  })
  it('读取前缀时不误报截断的多字节字符',()=>{
    expect(check('a.py',bytes('输出').slice(0,-1),true)).toBe('')
    expect(check('a.py',new Uint8Array([255]))).toContain('编码')
  })
})
