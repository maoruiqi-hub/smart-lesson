package com.smartcourse.backend.service;
import com.smartcourse.backend.common.BusinessException;
import java.util.Arrays;

/** Manual entry point only. No @Test, retries, file arguments, saved conversations or application context. */
public final class GeminiSmoke {
    public static void main(String[] args){
        if(!Arrays.equals(args,new String[]{"--once"})){System.out.println("Disabled");return;}
        String key=System.getenv("GEMINI_API_KEY");
        if(key==null||key.isBlank()){System.out.println("Missing GEMINI_API_KEY; 0 requests");return;}
        System.setProperty("jdk.httpclient.disableRetryConnect","true");
        System.setProperty("jdk.httpclient.enableAllMethodRetry","false");
        var o=new DirectModelClient.Options(DirectModelClient.DEFAULT_MODEL,64,40,false,true);
        System.out.println("Gemini model="+o.model()+" maxAttempts=1");
        long start=System.nanoTime();
        try{
            var response=new DirectModelClient().generate(true,"",key.strip(),o,AiScene.CHAT,"","请只回复 OK。",null,null);
            System.out.println("elapsedMs="+((System.nanoTime()-start)/1000000)+" HTTP "+response.status()+" ok="+response.text().strip().equals("OK")+" "+response.usage());
        }catch(BusinessException e){System.out.println("elapsedMs="+((System.nanoTime()-start)/1000000)+" code="+e.getCode()+" "+e.getMessage()+" usage unavailable");System.exit(2);}
        catch(Exception e){System.out.println("Unexpected error; no retry");System.exit(3);}
    }
}
