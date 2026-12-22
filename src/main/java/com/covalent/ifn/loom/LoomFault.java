package com.covalent.ifn.loom;

import java.util.Locale;

public enum LoomFault {
    POWER(1001), OFFLINE(1002), CHANGED(1003),
    RAM(1101), ALLOCATION(1102),
    NO_BOOT(1201), VOLUME(1202), KERNEL(1203), DUPLICATE(1204), DATA(1205),
    CONFIG(1301), ADAPTER(1302), ONBOARD(1303),
    MAINTENANCE(1401), ACCESS(1402), COMMAND(1403), FILE(1404), SESSION(1405),
    NETWORK(1501), ROUTE(1502), DEVICE(1503),
    JOB(1601), RESOURCE(1602), SCRIPT(1603), UNKNOWN(1999);

    public final String code;
    public final String key;
    LoomFault(int number) {
        code = "IFN-" + number;
        key = "shell.ifn.fault." + number;
    }

    public static LoomFault lookup(String query) {
        String code = query.strip().toUpperCase(Locale.ROOT);
        if (!code.startsWith("IFN-")) code = "IFN-" + code;
        for (var fault : values()) if (fault.code.equals(code)) return fault;
        return null;
    }

    public static LoomFault from(String detail) {
        if (detail == null || detail.isBlank()) return UNKNOWN;
        if (detail.startsWith("NO VOLUME A")) return NO_BOOT;
        if (detail.startsWith("NO VOLUME B")) return DATA;
        if (detail.startsWith("NO VOLUME")) return VOLUME;
        String token = detail.split(" ", 2)[0];
        if (token.startsWith("IFN-")) {
            var fault = lookup(token);
            return fault == null ? UNKNOWN : fault;
        }
        return switch (token) {
            case "E_FACTORY_OFFLINE", "E_SHUTDOWN" -> OFFLINE;
            case "E_FACTORY_CHANGED", "E_FACTORY_RESET" -> CHANGED;
            case "E_NO_MEMORY", "ENOMEM", "E_ALLOC", "E_ADDRESS", "E_STACK_OVERFLOW" -> ALLOCATION;
            case "E_NO_BOOT_VOLUME" -> NO_BOOT;
            case "E_VOLUME_SIZE", "E_VOLUME_FORMAT", "E_VOLUME_CRC", "ENOSPC" -> VOLUME;
            case "E_DUP_VOLUME" -> DUPLICATE;
            case "E_COMPUTE_CONFIG" -> CONFIG;
            case "E_PERM", "E_LOGIN", "E_AUTH_WAIT", "E_PASSWORD", "WAIT_ROOT_SETUP" -> ACCESS;
            case "E_SESSION", "E_CHANGED" -> SESSION;
            case "E_COMMAND", "E_ARITY", "E_PIPE", "E_MPM_QUOTE", "E_OUTPUT_LIMIT" -> COMMAND;
            case "E_ENCODING", "E_PATH", "E_EXIST", "E_NOTEMPTY", "E_CWD", "E_NOENT", "E_NOTDIR", "E_ISDIR", "E_FILE_CHANGED", "E_FILE_SIZE", "E_ROFS", "E_READONLY", "E_EDITOR_SIZE" -> FILE;
            case "E_IP", "E_IP_CONFLICT", "E_NO_NETWORK", "E_NO_SERVICE", "E_SERVICE_OFFLINE" -> NETWORK;
            case "E_NO_ROUTE", "E_ROUTE_LOOP", "E_HOP_LIMIT", "E_NO_SSH_SERVER" -> ROUTE;
            case "E_DEVICE", "E_NO_DEVICE", "E_DEVICE_OFFLINE", "E_NO_PORT", "E_SIDE" -> DEVICE;
            case "E_JOB_ID", "E_NOT_WAITING", "E_ORDER", "E_LOOM_DATA", "E_ORDER_PC", "E_NO_MODULE" -> JOB;
            case "E_JOB_LIMIT", "E_MODULE_LIMIT", "E_SESSION_LIMIT", "E_BUSY" -> RESOURCE;
            default -> token.startsWith("E_") || detail.startsWith("LoomScript line") ? SCRIPT : UNKNOWN;
        };
    }

    public static String tagged(String detail) {
        if (detail == null || detail.isBlank()) return UNKNOWN.code;
        var fault = from(detail);
        return detail.startsWith(fault.code) ? detail : fault.code + " " + detail;
    }
}
