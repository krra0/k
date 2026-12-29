package com.karar.vpn;

import libv2ray.Libv2ray;
import go.Seq;

public class TestCore {
    public static String version(android.content.Context context) {
        Seq.setContext(context);
        return Libv2ray.checkVersionX();
    }
}
