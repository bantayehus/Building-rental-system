package com.rentease.user;

import com.rentease.security.CurrentUser;
import com.rentease.user.UserDtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public List<UserResponse> list() {
        return service.list(CurrentUser.orgId()).stream().map(UserResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('OWNER')")
    public UserResponse create(@Valid @RequestBody CreateUserRequest r) {
        return UserResponse.from(service.create(CurrentUser.orgId(), r));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('OWNER')")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest r) {
        return UserResponse.from(service.update(CurrentUser.orgId(), id, CurrentUser.get().userId(), r));
    }
}
