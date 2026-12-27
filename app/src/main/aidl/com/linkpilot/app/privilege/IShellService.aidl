package com.linkpilot.app.privilege;

interface IShellService {
    String[] exec(String command);
    void destroy();
}
