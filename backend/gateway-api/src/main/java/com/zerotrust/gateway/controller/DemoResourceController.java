package com.zerotrust.gateway.controller;

import com.zerotrust.gateway.dto.ResourceResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/resource")
public class DemoResourceController {

    @GetMapping("/{id}")
    public ResponseEntity<ResourceResponse> getResource(
        @PathVariable("id") String id,
        @AuthenticationPrincipal Jwt jwt,
        HttpServletRequest request
    ) {
        String caller = (String) request.getAttribute("zt_caller");
        if (caller == null && jwt != null) {
            caller = "user:" + jwt.getClaimAsString("preferred_username");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("accountId", id);
        data.put("currency", "USD");
        data.put("balance", 125430.50);
        data.put("accountType", "CHECKING");
        data.put("institution", "Demo Central Financial Services");

        ResourceResponse response = ResourceResponse.success(id, caller, data);
        return ResponseEntity.ok(response);
    }
}
