package com.example.auth_service.dto;

import java.util.List;

public record AdminUserPage(List<AdminUserSummary> content, int page, int size, long totalElements, int totalPages) { }
