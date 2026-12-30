package com.smartcourse.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.nio.file.Path;
import java.util.Map;
import com.smartcourse.backend.controller.AuthController;
import com.smartcourse.backend.common.ApiResponse;
import com.smartcourse.backend.common.BusinessException;
import com.smartcourse.backend.dto.ApiRequests.LoginRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.ArrayList;
import java.util.Set;
import java.util.HashSet;

@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
@Controller
@Profile("portable")
public class PortableDemo implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder passwords;
    private volatile boolean ready;
    private final AuthController auth;
    private String ticket=System.getenv("WENSHU_ENTRY");
    private final long expires=System.nanoTime()+java.util.concurrent.TimeUnit.MINUTES.toNanos(5);

    @PostMapping("/portable-enter")
    @ResponseBody
    public synchronized ApiResponse<Map<String,Object>> enter(@RequestBody Map<String,String> body){
        if(!ready || ticket==null || ticket.length()<32 || System.nanoTime()>expires || !ticket.equals(body.get("ticket")))
            throw new BusinessException(401,"请使用启动窗口中的演示账号登录");
        ticket=null;
        return auth.login(new LoginRequest("demoTeacher",System.getenv("WENSHU_DEMO_PASSWORD")));
    }

    public PortableDemo(JdbcTemplate db, PasswordEncoder passwords, AuthController auth) {
        this.auth=auth;
        this.db = db;
        this.passwords = passwords;
    }

    @GetMapping({"/login","/register","/forgot-password","/teacher","/teacher/**","/student","/student/**"})
    public String spa() { return "forward:/index.html"; }

    @GetMapping("/portable-ready")
    @ResponseBody
    public String ready() { return ready ? "course-ready" : "starting"; }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws Exception {
        try(var connection=db.getDataSource().getConnection()){
            if(!connection.getMetaData().getURL().startsWith("jdbc:h2:file:"))
                throw new IllegalStateException("便携演示仅支持本机 H2 专用库");
        }
        if(db.queryForObject("select count(*) from `user`",Long.class)==0){
            var data=new ObjectMapper().readTree(Path.of("seed.json").toFile());
            String password=System.getenv("WENSHU_DEMO_PASSWORD");
            if(password==null||password.length()<12)throw new IllegalArgumentException("缺少演示登录配置");
            String hash=passwords.encode(password);
            for(var u:data.path("accounts")){
                db.update("insert into `user` (id,username,real_name,user_type,status,deleted,password_hash,created_at,updated_at) "+
                    "values (?,?,?,?,'ENABLED',false,?,current_timestamp,current_timestamp)",
                    u.get(0).asLong(),u.get(1).asText(),u.get(2).asText(),u.get(3).asText(),hash);
            }
            Set<String> json=new HashSet<>(db.queryForList(
                "select lower(table_name)||'.'||lower(column_name) from information_schema.columns where lower(data_type)='json'",String.class));
            for(var group:data.path("tables"))insert(group,json);
        }
        if ("1".equals(System.getenv("WENSHU_MONITOR"))){
            Thread watcher = new Thread(() -> {
                try { System.in.read(); } catch (java.io.IOException ignored) { }
                System.exit(0);
            }, "portable-console");
            watcher.setDaemon(true);
            watcher.start();
        }
        ready=true;
    }

    private String identifier(JsonNode node){
        String name=node.asText();
        if(!name.matches("[a-z_][a-z_0-9]*"))throw new IllegalArgumentException("演示数据字段无效");
        return name;
    }

    private void insert(JsonNode group,Set<String> json){
        String table=identifier(group.get("table"));
        var columns=new ArrayList<String>();
        var args=new ArrayList<String>();
        for(var column:group.get("columns")){
            String key=identifier(column);
            columns.add("`"+key+"`");
            args.add(json.contains(table+"."+key)?"? FORMAT JSON":"?");
        }
        var records=new ArrayList<Object[]>();
        for(var row:group.get("rows")){
            var values=new Object[columns.size()];
            for(int i=0;i<values.length;i++)values[i]=row.get(i).asText(null);
            records.add(values);
        }
        db.batchUpdate("insert into `"+table+"` ("+String.join(",",columns)+") values ("+String.join(",",args)+")",records);
    }
}
