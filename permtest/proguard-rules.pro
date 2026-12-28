-keep class ru.nickstokes215.testpermissions.LspDiagHook { *; }
-keep class ru.nickstokes215.testpermissions.LspStatus {
    public static boolean isSelfHooked();
    public static int getXposedApiVersion();
}
