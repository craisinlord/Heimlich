package com.craisinlord.heimlich.core;

public interface FreezeListener {
    void onFreeze(FreezeRecord record);

    void onHang(String side, long busyMs, String report);
}
