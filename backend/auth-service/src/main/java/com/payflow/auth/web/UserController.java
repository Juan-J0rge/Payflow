package com.payflow.auth.web;

import com.payflow.auth.service.UserService;
import com.payflow.auth.web.dto.AuthDtos.UserResponse;
import com.payflow.common.web.PageResponse;
import com.payflow.common.web.Pagination;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Tag(name = "Usuários")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/api/users/me")
    @Operation(summary = "Dados do usuário autenticado")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(userService.get(UUID.fromString(jwt.getSubject())));
    }

    @GetMapping("/api/admin/users")
    @Operation(summary = "Listar usuários (ADMIN)")
    public PageResponse<UserResponse> list(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        var pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(userService.list(pageable), UserResponse::from);
    }
}
