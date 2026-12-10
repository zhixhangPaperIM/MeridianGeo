package io.meridian.geotz.core.privilege;

interface IPrivilegedBridge {
    void destroy() = 16777114;
    int getUid() = 1;
    boolean grantMockLocation(String packageName) = 2;
    String setSystemTimeZone(String zoneId) = 3;
    boolean restoreAutoTimeZone() = 4;
    String getSystemTimeZone() = 5;
}
