package dev.pengdeng.locationlab;

/** User-designated simulation fixture; never use this as Android ID or a host DID. */
public final class MiniappIdPreset {
    public static final String ID = "a4c7dfa30d5e2a9f52154fd83ad0624855af7564a8be65002cbcbcfa3e5da5a3";
    private MiniappIdPreset() {}
    public static String initial(String saved) { return MiniappDeviceIdProxy.valid(saved) ? saved : ID; }
}
