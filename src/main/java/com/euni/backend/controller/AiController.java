package com.euni.backend.controller;

import com.euni.backend.dto.request.AiGenerateRequest;
import com.euni.backend.service.GeminiAiService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.bind.annotation.CrossOrigin;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", maxAge = 3600)
public class AiController {

    private final GeminiAiService geminiAiService;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Map<String, ActiveAiSession> activeSessions = new ConcurrentHashMap<>();

    @Getter
    public static class ActiveAiSession {
        private final SseEmitter emitter;
        private final AtomicBoolean cancelled = new AtomicBoolean(false);
        private volatile Future<?> future;

        public ActiveAiSession(SseEmitter emitter) {
            this.emitter = emitter;
        }

        public void setFuture(Future<?> future) {
            this.future = future;
        }

        public void cancel() {
            cancelled.set(true);
            if (future != null && !future.isDone()) {
                future.cancel(true);
            }
            try {
                emitter.complete();
            } catch (Exception ignored) {}
        }

        public boolean isCancelled() {
            return cancelled.get() || Thread.currentThread().isInterrupted();
        }
    }

    @PostMapping(value = "/generate-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter generateStream(@RequestBody AiGenerateRequest request, java.security.Principal principal) {
        SseEmitter emitter = new SseEmitter(180000L);

        String username = principal != null ? principal.getName() : "anonymous";
        String lockKey = username;

        // Nếu người dùng đã có yêu cầu AI đang xử lý: tự động hủy phiên cũ để ưu tiên yêu cầu mới nhất
        ActiveAiSession previousSession = activeSessions.remove(lockKey);
        if (previousSession != null) {
            log.info("User {} gửi yêu cầu mới, tự động hủy phiên AI đang chạy cũ", username);
            previousSession.cancel();
        }

        ActiveAiSession currentSession = new ActiveAiSession(emitter);
        activeSessions.put(lockKey, currentSession);

        Runnable cleanup = () -> {
            ActiveAiSession s = activeSessions.get(lockKey);
            if (s == currentSession) {
                activeSessions.remove(lockKey);
            }
            currentSession.cancel();
        };

        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        SecurityContext context = SecurityContextHolder.getContext();
        Future<?> future = executor.submit(DelegatingSecurityContextRunnable.create(() -> {
            try {
                geminiAiService.streamGenerate(request, emitter, username, currentSession.getCancelled());
            } finally {
                ActiveAiSession s = activeSessions.get(lockKey);
                if (s == currentSession) {
                    activeSessions.remove(lockKey);
                }
            }
        }, context));

        currentSession.setFuture(future);

        return emitter;
    }

    @PostMapping("/stop-stream")
    public ResponseEntity<?> stopStream(java.security.Principal principal) {
        String username = principal != null ? principal.getName() : "anonymous";
        ActiveAiSession session = activeSessions.remove(username);
        if (session != null) {
            session.cancel();
            log.info("User {} gọi API /stop-stream: đã dừng phiên AI và ngắt kết nối Gemini", username);
        }
        return ResponseEntity.ok(Map.of("success", true, "message", "Đã dừng xử lý AI"));
    }
}

