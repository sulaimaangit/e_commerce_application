package com.example.auth_service.dto;

/** Public sign-in options for the login page. The Google client id is not a secret. */
public record AuthConfigResponse(boolean googleEnabled, String googleClientId) { }
