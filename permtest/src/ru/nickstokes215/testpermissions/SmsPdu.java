package ru.nickstokes215.testpermissions;

import java.nio.charset.StandardCharsets;
import java.util.Calendar;

/**
 * SMS-DELIVER по 3GPP, без SMSC.
 * Цифры — swapped BCD, буквенный отправитель — GSM 7-bit.
 * Текст всегда UCS-2, не больше 70 символов в одном PDU.
 */
public final class SmsPdu {

    public final byte[] bytes;
    public final String sender;
    public final String body;
    public final boolean alphanumeric;
    public final String kind;

    private SmsPdu(byte[] bytes, String sender, String body, boolean alphanumeric, String kind) {
        this.bytes = bytes;
        this.sender = sender;
        this.body = body;
        this.alphanumeric = alphanumeric;
        this.kind = kind;
    }

    public static SmsPdu deliver(String sender, String text) {
        if (sender == null || sender.trim().length() == 0) {
            throw new IllegalArgumentException("пустой отправитель");
        }
        String raw = sender.trim();
        String body = text == null ? "" : text;
        if (body.length() > 70) {
            body = body.substring(0, 70);
        }
        boolean letters = false;
        String shown = raw;
        boolean plus = raw.startsWith("+");
        String rest = plus ? raw.substring(1) : raw;
        boolean digits = rest.length() > 0;
        for (int i = 0; i < rest.length(); i++) {
            char ch = rest.charAt(i);
            if (ch < '0' || ch > '9') {
                digits = false;
                break;
            }
        }
        byte[] address;
        String kind;
        if (plus && !digits) {
            throw new IllegalArgumentException("плюс только перед цифрами");
        }
        if (digits) {
            address = number(plus, rest);
            kind = plus ? Tr.t("международный") : Tr.t("национальный");
            shown = plus ? "+" + rest : rest;
        } else {
            letters = true;
            if (raw.length() > 11) {
                raw = raw.substring(0, 11);
            }
            address = alpha(raw);
            kind = "буквенный";
            shown = raw;
        }
        byte[] encoded = body.getBytes(StandardCharsets.UTF_16BE);
        byte[] pdu = new byte[1 + 1 + address.length + 1 + 1 + 7 + 1 + encoded.length];
        int at = 0;
        pdu[at++] = 0x00;
        pdu[at++] = 0x04;
        System.arraycopy(address, 0, pdu, at, address.length);
        at += address.length;
        pdu[at++] = 0x00;
        pdu[at++] = 0x08;
        byte[] stamp = stamp();
        System.arraycopy(stamp, 0, pdu, at, stamp.length);
        at += stamp.length;
        pdu[at++] = (byte) encoded.length;
        System.arraycopy(encoded, 0, pdu, at, encoded.length);
        return new SmsPdu(pdu, shown, body, letters, kind);
    }

    public String hex() {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }

    /** Международный или национальный номер: длина в цифрах, TOA, полубайты с F на хвосте. */
    private static byte[] number(boolean international, String digits) {
        if (digits.length() == 0 || digits.length() > 20) {
            throw new IllegalArgumentException("длина номера");
        }
        for (int i = 0; i < digits.length(); i++) {
            char ch = digits.charAt(i);
            if (ch < '0' || ch > '9') {
                throw new IllegalArgumentException("не цифра");
            }
        }
        int pairs = (digits.length() + 1) / 2;
        byte[] out = new byte[2 + pairs];
        out[0] = (byte) digits.length();
        out[1] = (byte) (international ? 0x91 : 0x81);
        for (int i = 0; i < digits.length(); i++) {
            int d = digits.charAt(i) - '0';
            if ((i & 1) == 0) {
                out[2 + i / 2] = (byte) d;
            } else {
                out[2 + i / 2] |= (byte) (d << 4);
            }
        }
        if ((digits.length() & 1) == 1) {
            out[out.length - 1] |= (byte) 0xF0;
        }
        return out;
    }

    /** Буквенный отправитель: TOA 0xD0, длина — полезные полубайты упакованного GSM 7-bit. */
    private static byte[] alpha(String text) {
        if (text.length() > 11) {
            text = text.substring(0, 11);
        }
        byte[] septets = new byte[text.length()];
        for (int i = 0; i < text.length(); i++) {
            int gsm = gsm(text.charAt(i));
            if (gsm < 0) {
                throw new IllegalArgumentException(Tr.t("символ вне GSM 7-bit: ") + text.charAt(i));
            }
            septets[i] = (byte) gsm;
        }
        byte[] packed = pack(septets);
        int semi = (septets.length * 7 + 3) / 4;
        byte[] out = new byte[2 + packed.length];
        out[0] = (byte) semi;
        out[1] = (byte) 0xD0;
        System.arraycopy(packed, 0, out, 2, packed.length);
        return out;
    }

    private static byte[] pack(byte[] septets) {
        int length = septets.length;
        byte[] ret = new byte[(length * 7 + 7) / 8];
        for (int i = 0; i < length; i++) {
            int bit = i * 7;
            int at = bit / 8;
            int shift = bit % 8;
            int septet = septets[i] & 0x7F;
            ret[at] |= (byte) (septet << shift);
            if (shift > 1) {
                ret[at + 1] |= (byte) (septet >> (8 - shift));
            }
        }
        return ret;
    }

    /** Базовый GSM, без расширения. Латиница отправителя, не текст сообщения. */
    private static int gsm(char ch) {
        if (ch == '@') return 0x00;
        if (ch == ' ') return 0x20;
        if (ch >= 'A' && ch <= 'Z') return ch;
        if (ch >= 'a' && ch <= 'z') return ch;
        if (ch >= '0' && ch <= '9') return ch;
        switch (ch) {
            case '!': return 0x21;
            case '"': return 0x22;
            case '#': return 0x23;
            case '%': return 0x25;
            case '&': return 0x26;
            case '\'': return 0x27;
            case '(': return 0x28;
            case ')': return 0x29;
            case '*': return 0x2A;
            case '+': return 0x2B;
            case ',': return 0x2C;
            case '-': return 0x2D;
            case '.': return 0x2E;
            case '/': return 0x2F;
            case ':': return 0x3A;
            case ';': return 0x3B;
            case '<': return 0x3C;
            case '=': return 0x3D;
            case '>': return 0x3E;
            case '?': return 0x3F;
            default: return -1;
        }
    }

    private static byte[] stamp() {
        Calendar calendar = Calendar.getInstance();
        int offset = calendar.get(Calendar.ZONE_OFFSET) + calendar.get(Calendar.DST_OFFSET);
        int quarters = offset / (15 * 60 * 1000);
        boolean west = quarters < 0;
        if (west) {
            quarters = -quarters;
        }
        byte zone = bcd(quarters);
        if (west) {
            zone |= 0x08;
        }
        return new byte[] {
                bcd(calendar.get(Calendar.YEAR) % 100),
                bcd(calendar.get(Calendar.MONTH) + 1),
                bcd(calendar.get(Calendar.DAY_OF_MONTH)),
                bcd(calendar.get(Calendar.HOUR_OF_DAY)),
                bcd(calendar.get(Calendar.MINUTE)),
                bcd(calendar.get(Calendar.SECOND)),
                zone
        };
    }

    /** Десятки в младшем полубайте, единицы в старшем. */
    private static byte bcd(int value) {
        int tens = (value / 10) % 10;
        int ones = value % 10;
        return (byte) ((ones << 4) | tens);
    }
}
