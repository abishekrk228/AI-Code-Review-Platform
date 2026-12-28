
package com.codereview.backend.dto;

public record UserResponse(
    Long id,
    String username,
    String email
) {}
