package com.smartcourse.backend.service;
import com.smartcourse.backend.common.BusinessException;
import java.io.*;

final class AiErrors {
    private AiErrors(){}
    static BusinessException invalid(){return new BusinessException(502,"本次结果格式异常或不完整，未保存。请人工复核。");}
    static BusinessException unavailable(){return new BusinessException(503,"当前服务尚未配置，可继续人工处理。");}
    static BusinessException file(){return new BusinessException(422,"附件内容无法可靠读取，请检查格式、大小和文件权限或改为人工查看。");}
    static BusinessException stopped(){return new BusinessException(499,"已停止生成。");}
    static BusinessException timeout(){return new BusinessException(504,"生成超时，请稍后再试或使用人工处理。");}
    static BusinessException network(){return new BusinessException(503,"暂时无法连接生成服务，请稍后再试。");}
    static BusinessException http(int code,String body){
        String text=switch(code){
            case 400 -> body.contains("API_KEY_INVALID")?"服务认证未通过，请联系管理员。":
                    body.contains("location")?"当前地区无法使用此服务。":"服务无法处理本次输入，请检查内容。";
            case 401 -> "服务认证未通过，请联系管理员。";
            case 403 -> "当前服务的权限或地区受限，请联系管理员。";
            case 404 -> "当前服务的模型或接口不可用。";
            case 429 -> "当前请求较多，请稍后再试。";
            case 500,502,503 -> "上游服务暂时不可用，请稍后再试。";
            default -> "本次生成未完成，请稍后再试。";
        };
        return new BusinessException(code==429?429:502,text+" (HTTP "+code+")");
    }
    static BusinessException blocked(){return new BusinessException(422,"本次内容未通过安全检查，请调整输入或改为人工处理。");}
}
