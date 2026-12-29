package dev.netswitch;

interface IShellService {
    void destroy();
    String exec(String command);
}
