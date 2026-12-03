package com.nexjob.platform.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Limitador de tasa en memoria (ventana deslizante) con cota maxima de llaves y purga
 * periodica para prevenir agotamiento de memoria (OutOfMemoryError) ante ataques desde
 * multiples IPs/correos.
 */
@Component
public class RateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;
    private static final Duration STALE_ENTRY_TTL = Duration.ofHours(2);

    private final ConcurrentHashMap<String, Deque<Instant>> hits = new ConcurrentHashMap<>();

    /** Devuelve true si la solicitud se permite (y la registra); false si se excedio el limite. */
    public boolean tryAcquire(String key, int maxRequests, Duration window) {
        if (hits.size() >= MAX_TRACKED_KEYS && !hits.containsKey(key)) {
            evictStaleEntries();
            if (hits.size() >= MAX_TRACKED_KEYS) {
                return false;
            }
        }

        Deque<Instant> timestamps = hits.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        synchronized (timestamps) {
            Instant now = Instant.now();
            Instant cutoff = now.minus(window);
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    /** Limpia contadores tras un inicio de sesion exitoso para no penalizar al usuario legitimo. */
    public void reset(String key) {
        hits.remove(key);
    }

    @Scheduled(fixedDelay = 5 * 60 * 1000)
    public void evictStaleEntries() {
        Instant cutoff = Instant.now().minus(STALE_ENTRY_TTL);
        hits.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst().isBefore(cutoff)) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
