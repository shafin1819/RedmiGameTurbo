package com.redmi.gameturbo;

interface IShellService {
    void destroy() = 16777114;
    String exec(String cmd) = 1;
    void inject(int action, float x, float y, long downTime, int pointerId) = 2;
}
