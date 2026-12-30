package com.neu.CoursePlatform.controller;

import com.neu.CoursePlatform.common.Auth;
import com.neu.CoursePlatform.common.Result;
import com.neu.CoursePlatform.dto.LoginResponse;
import com.neu.CoursePlatform.entity.Teacher;
import com.neu.CoursePlatform.integration.CourseWeaveSession;
import com.neu.CoursePlatform.service.TeacherService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/teachers")
public class TeacherController {

    private final TeacherService teacherService;
    private final Auth auth;

    public TeacherController(TeacherService teacherService, Auth auth) {
        this.teacherService = teacherService;
        this.auth = auth;
    }

    /** 注册 | 公开 */
    @PostMapping("/register")
    public Result<Void> register(@RequestBody Teacher teacher) {
        if (teacher == null) return Result.fail("教师信息不能为空");
        if (isBlank(teacher.getUsername())) return Result.fail("用户名不能为空");
        if (isBlank(teacher.getPassword())) return Result.fail("密码不能为空");
        if (isBlank(teacher.getName())) return Result.fail("姓名不能为空");
        teacher.setUsername(teacher.getUsername().trim());
        teacher.setPassword(teacher.getPassword().trim());
        teacher.setName(teacher.getName().trim());
        if (isBlank(teacher.getTeacherNo())) teacher.setTeacherNo(null);
        if (teacherService.register(teacher)) return Result.ok();
        return Result.fail("注册失败");
    }

    /** 登录 | 公开 */
    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody Teacher req, HttpSession session) {
        if (req == null) return Result.fail("账号或密码错误");
        Teacher teacher = teacherService.login(req.getUsername(), req.getPassword());
        if (teacher == null) return Result.fail("账号或密码错误");
        // 同一会话只保留一种身份，避免混合角色会话
        session.removeAttribute("student");
        session.removeAttribute(CourseWeaveSession.ATTRIBUTE);
        session.setAttribute("teacher", sessionTeacher(teacher));
        return Result.ok(LoginResponse.fromTeacher(teacher));
    }

    /** 模糊搜索教师 | 登录用户 */
    @GetMapping("/search")
    public Result<List<Teacher>> search(@RequestParam String keyword, HttpSession session) {
        if (!auth.isLoggedIn(session)) return Result.fail("请先登录");
        return Result.ok(teacherService.searchByKeyword(keyword));
    }

    /** 全部教师列表 | admin */
    @GetMapping("/list")
    public Result<List<Teacher>> list(HttpSession session) {
        if (!auth.isAdmin(session)) return Result.fail("无权限");
        return Result.ok(teacherService.list());
    }

    /** 按教职工码查教师 | admin */
    @GetMapping("/{teacherNo}")
    public Result<Teacher> getByNo(@PathVariable String teacherNo, HttpSession session) {
        if (!auth.isAdmin(session)) return Result.fail("无权限");
        Teacher t = teacherService.getById(teacherNo);
        return t != null ? Result.ok(t) : Result.fail("教师不存在");
    }

    /** 修改教师 | admin */
    @PutMapping("/{teacherNo}")
    public Result<Void> update(@PathVariable String teacherNo, @RequestBody Teacher teacher, HttpSession session) {
        if (!auth.isAdmin(session)) return Result.fail("无权限");
        if (teacher == null || isBlank(teacher.getName())) return Result.fail("姓名不能为空");
        teacher.setTeacherNo(teacherNo);
        return teacherService.updateById(teacher) ? Result.ok() : Result.fail("教师不存在或更新失败");
    }

    /** 删除教师 | admin */
    @DeleteMapping("/{teacherNo}")
    public Result<Void> delete(@PathVariable String teacherNo, HttpSession session) {
        if (!auth.isAdmin(session)) return Result.fail("无权限");
        teacherService.removeById(teacherNo);
        return Result.ok();
    }

    private Teacher sessionTeacher(Teacher source) {
        Teacher teacher = new Teacher();
        teacher.setTeacherNo(source.getTeacherNo());
        teacher.setName(source.getName());
        teacher.setUsername(source.getUsername());
        teacher.setCollege(source.getCollege());
        teacher.setMajor(source.getMajor());
        teacher.setRole(source.getRole());
        return teacher;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
