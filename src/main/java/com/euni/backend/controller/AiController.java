package com.euni.backend.controller;

import com.euni.backend.dto.request.AiGenerateRequest;
import com.euni.backend.service.GeminiAiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.bind.annotation.CrossOrigin;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
public class AiController {

    private final GeminiAiService geminiAiService;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Set<String> activeGeneratingUsers = ConcurrentHashMap.newKeySet();

    @PostMapping(value = "/generate-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter generateStream(@RequestBody AiGenerateRequest request, java.security.Principal principal) {
        SseEmitter emitter = new SseEmitter(180000L);

        String username = principal != null ? principal.getName() : "anonymous";
        String lockKey = username;

        // Chặn spam request concurrent từ cùng 1 user ở backend
        if (!activeGeneratingUsers.add(lockKey)) {
            log.warn("User {} đang có yêu cầu AI đang xử lý, chặn spam request", username);
            try {
                emitter.send(SseEmitter.event()
                        .name("error")
                        .data("{\"error\": \"Yêu cầu trước đó đang được xử lý. Vui lòng chờ hoàn tất trước khi gửi tiếp.\"}"));
                emitter.complete();
            } catch (IOException ignored) {}
            return emitter;
        }

        emitter.onCompletion(() -> activeGeneratingUsers.remove(lockKey));
        emitter.onTimeout(() -> activeGeneratingUsers.remove(lockKey));
        emitter.onError(e -> activeGeneratingUsers.remove(lockKey));

        SecurityContext context = SecurityContextHolder.getContext();
        executor.execute(DelegatingSecurityContextRunnable.create(() -> {
            try {
                geminiAiService.streamGenerate(request, emitter, username);
            } finally {
                activeGeneratingUsers.remove(lockKey);
            }
        }, context));

        return emitter;
    }
}

