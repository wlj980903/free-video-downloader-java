package com.saveany.service;

import com.saveany.model.User;
import com.saveany.repository.UserRepository;
import com.saveany.security.JwtService;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class AuthService {

    private static final Pattern EMAIL = Pattern.compile("^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$");

    private final UserRepository userRepository;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    public Map<String, Object> register(String email, String password) {
        if (!EMAIL.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "邮箱格式不正确");
        }
        String pwdErr = validatePassword(password);
        if (pwdErr != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, pwdErr);
        }
        if (userRepository.findByEmail(email) != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "该邮箱已注册");
        }
        String hash = BCrypt.hashpw(password, BCrypt.gensalt());
        User user = userRepository.create(email, hash);
        String token = jwtService.createToken(user.getId(), email);
        Map<String, Object> userMap = new LinkedHashMap<String, Object>();
        userMap.put("id", user.getId());
        userMap.put("email", email);
        userMap.put("is_vip", false);
        userMap.put("vip_expire_at", null);

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("token", token);
        data.put("user", userMap);
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("success", true);
        resp.put("data", data);
        return resp;
    }

    public Map<String, Object> login(String email, String password) {
        User user = userRepository.findByEmail(email);
        if (user == null || !BCrypt.checkpw(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "邮箱或密码错误");
        }
        String token = jwtService.createToken(user.getId(), user.getEmail());
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("token", token);
        data.put("user", buildUserResponse(user));
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("success", true);
        resp.put("data", data);
        return resp;
    }

    public Map<String, Object> me(User user) {
        Map<String, Object> resp = new LinkedHashMap<String, Object>();
        resp.put("success", true);
        resp.put("data", buildUserResponse(user));
        return resp;
    }

    public Map<String, Object> buildUserResponse(User user) {
        boolean isVip = userRepository.isVipActive(user);
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put("id", user.getId());
        map.put("email", user.getEmail());
        map.put("is_vip", isVip);
        map.put("vip_expire_at", isVip ? user.getVipExpireAt() : null);
        return map;
    }

    private String validatePassword(String password) {
        if (password == null || password.length() < 6) {
            return "密码长度不能少于 6 位";
        }
        if (password.length() > 50) {
            return "密码长度不能超过 50 位";
        }
        return null;
    }
}
