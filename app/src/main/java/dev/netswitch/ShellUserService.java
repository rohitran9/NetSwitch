package dev.netswitch;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * Ephemeral Shizuku UserService that runs a single shell command with shell (ADB) UID
 * and exits immediately when unbound, keeping idle memory at 0 MB.
 */
public class ShellUserService extends IShellService.Stub {

    @Override
    public void destroy() {
        System.exit(0);
    }

    @Override
    public String exec(String command) {
        StringBuilder output = new StringBuilder();
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"sh", "-c", command});
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()));
                 BufferedReader errReader = new BufferedReader(
                    new InputStreamReader(process.getErrorStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
                while ((line = errReader.readLine()) != null) {
                    output.append("ERR: ").append(line).append('\n');
                }
            }
            int code = process.waitFor();
            if (code != 0) {
                output.append("EXIT=").append(code);
            }
        } catch (Exception e) {
            return "ERR: " + e.getMessage();
        }
        return output.toString().trim();
    }
}
