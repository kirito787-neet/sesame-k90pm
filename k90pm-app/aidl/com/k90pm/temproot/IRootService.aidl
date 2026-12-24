package com.k90pm.temproot;

interface IRootService {
    String exec(String cmd) = 1;
    String stageTimer(in byte[] data) = 2;
    void startExploit() = 3;
    void destroy() = 16777114;
}
