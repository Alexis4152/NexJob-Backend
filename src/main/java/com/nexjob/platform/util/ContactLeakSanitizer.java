package com.nexjob.platform.util;

import java.util.regex.Pattern;

/**
 * Sanitizador Anti-Bypass para mensajes y textos previos a la confirmacion de una contratacion.
 * Detecta y enmascara numeros telefonicos (8 a 13 digitos incluso separados por espacios, puntos
 * o guiones), direcciones de correo electronico y enlaces de mensajeria externa (WhatsApp, Telegram).
 */
public final class ContactLeakSanitizer {

    private static final Pattern PHONE_PATTERN = Pattern.compile("(?<!\\d)(?:\\+?52[\\s.-]?)?(?:\\d[\\s.-]?){7,12}\\d(?!\\d)");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}");
    private static final Pattern EXTERNAL_LINK_PATTERN = Pattern.compile("(?i)\\b(?:wa\\.me|t\\.me|whatsapp\\.com)\\S*");

    public static final String FILTERED_PLACEHOLDER = "[Dato de contacto oculto hasta confirmar el servicio]";

    private ContactLeakSanitizer() {
    }

    public record SanitizedResult(String content, boolean wasFiltered) {
    }

    public static SanitizedResult sanitize(String text) {
        if (text == null || text.isBlank()) {
            return new SanitizedResult(text == null ? "" : text, false);
        }
        String filtered = PHONE_PATTERN.matcher(text).replaceAll(FILTERED_PLACEHOLDER);
        filtered = EMAIL_PATTERN.matcher(filtered).replaceAll(FILTERED_PLACEHOLDER);
        filtered = EXTERNAL_LINK_PATTERN.matcher(filtered).replaceAll(FILTERED_PLACEHOLDER);
        boolean wasFiltered = !filtered.equals(text);
        return new SanitizedResult(filtered, wasFiltered);
    }
}
