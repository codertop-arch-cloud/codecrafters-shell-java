import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;

public class Main {

    private static final String[] BUILTINS = {"echo", "exit", "type", "pwd", "cd", "jobs"};

    private static class BackgroundJob {
        int jobNumber;
        long pid;
        String commandString;
        Process process;

        public BackgroundJob(int jobNumber, long pid, String commandString, Process process) {
            this.jobNumber = jobNumber;
            this.pid = pid;
            this.commandString = commandString;
            this.process = process;
        }
    }

    private static final ArrayList<BackgroundJob> jobList = new ArrayList<>();
    private static String currentDirectory = System.getProperty("user.dir");

    private static void reapBeforePrompt() {
        StringBuilder sb = new StringBuilder();
        ArrayList<BackgroundJob> completedJobs = new ArrayList<>();

        int n = jobList.size();
        for (int i = 0; i < n; i++) {
            BackgroundJob job = jobList.get(i);
            char marker = ' ';
            if (i == n - 1) {
                marker = '+';
            } else if (i == n - 2) {
                marker = '-';
            }

            boolean isAlive = job.process.isAlive();
            if (isAlive) {
                try {
                    isAlive = !job.process.waitFor(10, java.util.concurrent.TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }

            if (!isAlive) {
                String statusField = String.format("%-24s", "Done");
                String line = "[" + job.jobNumber + "]" + marker + "  " + statusField + job.commandString;
                sb.append(line).append("\n");
                completedJobs.add(job);
            }
        }

        if (!completedJobs.isEmpty()) {
            jobList.removeAll(completedJobs);
            System.out.print(sb.toString());
            System.out.flush();
        }
    }

    private static File findInPath(String cmd) {
        String pathEnv = System.getenv("PATH");

        if (pathEnv == null) {
            return null;
        }

        String[] paths = pathEnv.split(File.pathSeparator);

        for (String dir : paths) {
            File file = new File(dir, cmd);

            if (file.exists() && file.canExecute()) {
                return file;
            }
        }

        return null;
    }

    private static String[] parseInput(String input) {

        ArrayList<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

        for (int i = 0; i < input.length(); i++) {

            char c = input.charAt(i);

            // backslash inside double quotes
            if (c == '\\' && inDoubleQuote) {

                if (i + 1 < input.length()) {
                    char next = input.charAt(i + 1);

                    if (next == '"' || next == '\\') {
                        current.append(next);
                        i++;
                    } else {
                        current.append('\\');
                    }
                } else {
                    current.append('\\');
                }
            }

            // backslash outside quotes
            else if (c == '\\'
                    && !inSingleQuote
                    && !inDoubleQuote) {

                if (i + 1 < input.length()) {
                    current.append(input.charAt(i + 1));
                    i++;
                }
            }

            // single quotes
            else if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
            }

            // double quotes
            else if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
            }

            // whitespace outside quotes
            else if (Character.isWhitespace(c)
                    && !inSingleQuote
                    && !inDoubleQuote) {

                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            }

            // normal char
            else {
                current.append(c);
            }
        }

        if (current.length() > 0) {
            tokens.add(current.toString());
        }

        return tokens.toArray(new String[0]);
    }

    private static void enableRawMode() throws Exception {
        new ProcessBuilder("stty", "-icanon", "-echo")
                .inheritIO()
                .start()
                .waitFor();
    }

    private static void disableRawMode() throws Exception {
        new ProcessBuilder("stty", "icanon", "echo")
                .inheritIO()
                .start()
                .waitFor();
    }

    private static String readLineWithTabCompletion() throws Exception {
        StringBuilder buffer = new StringBuilder();
        int c;

        while ((c = System.in.read()) != -1) {

            if (c == '\n' || c == '\r') {
                System.out.print("\n");
                System.out.flush();
                break;
            }

            if (c == '\t') {
                String prefix = buffer.toString();
                String match = null;
                int matchCount = 0;

                for (String b : BUILTINS) {
                    if (!prefix.isEmpty() && b.startsWith(prefix)) {
                        match = b;
                        matchCount++;
                    }
                }

                if (matchCount == 1) {
                    String completion = match.substring(prefix.length()) + " ";
                    buffer.append(completion);
                    System.out.print(completion);
                    System.out.flush();
                }
                continue;
            }

            if (c == 127 || c == 8) { // backspace/DEL
                if (buffer.length() > 0) {
                    buffer.deleteCharAt(buffer.length() - 1);
                    System.out.print("\b \b");
                    System.out.flush();
                }
                continue;
            }

            char ch = (char) c;
            buffer.append(ch);
            System.out.print(ch);
            System.out.flush();
        }

        if (c == -1 && buffer.length() == 0) {
            return null;
        }

        return buffer.toString();
    }

    private static boolean executeBuiltin(String command, String[] tokens, boolean redirectOutput, String outputFile, boolean appendOutput, boolean redirectError, String errorFile, boolean appendError) throws Exception {
        if (command.equals("exit")) {
            disableRawMode();
            System.exit(0);
            return true;
        }
        else if (command.equals("echo")) {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < tokens.length; i++) {
                sb.append(tokens[i]);
                if (i < tokens.length - 1) {
                    sb.append(" ");
                }
            }
            String output = sb.toString();
            if (redirectOutput) {
                java.io.PrintWriter writer = new java.io.PrintWriter(new FileWriter(outputFile, appendOutput));
                writer.println(output);
                writer.close();
            } else {
                System.out.println(output);
            }
            if (redirectError) {
                new java.io.PrintWriter(new FileWriter(errorFile, appendError)).close();
            }
            return true;
        }
        else if (command.equals("pwd")) {
            String output = currentDirectory;
            if (redirectOutput) {
                java.io.PrintWriter writer = new java.io.PrintWriter(new FileWriter(outputFile, appendOutput));
                writer.println(output);
                writer.close();
            } else {
                System.out.println(output);
            }
            if (redirectError) {
                new java.io.PrintWriter(new FileWriter(errorFile, appendError)).close();
            }
            return true;
        }
        else if (command.equals("cd")) {
            if (tokens.length < 2) {
                return true;
            }
            String path = tokens[1];
            File dir;
            if (path.equals("~")) {
                dir = new File(System.getenv("HOME"));
            } else if (path.startsWith("/")) {
                dir = new File(path);
            } else {
                dir = new File(currentDirectory, path);
            }
            if (dir.exists() && dir.isDirectory()) {
                currentDirectory = dir.getCanonicalPath();
            } else {
                System.out.println("cd: " + path + ": No such file or directory");
            }
            return true;
        }
        else if (command.equals("type")) {
            if (tokens.length < 2) {
                return true;
            }
            String arg = tokens[1];
            String output;
            if (arg.equals("echo")
                    || arg.equals("exit")
                    || arg.equals("type")
                    || arg.equals("pwd")
                    || arg.equals("cd")
                    || arg.equals("jobs")) {
                output = arg + " is a shell builtin";
            } else {
                File file = findInPath(arg);
                if (file != null) {
                    output = arg + " is " + file.getAbsolutePath();
                } else {
                    output = arg + ": not found";
                }
            }
            if (redirectOutput) {
                java.io.PrintWriter writer = new java.io.PrintWriter(new FileWriter(outputFile, appendOutput));
                writer.println(output);
                writer.close();
            } else {
                System.out.println(output);
            }
            if (redirectError) {
                new java.io.PrintWriter(new FileWriter(errorFile, appendError)).close();
            }
            return true;
        }
        else if (command.equals("jobs")) {
            StringBuilder sb = new StringBuilder();
            ArrayList<BackgroundJob> completedJobs = new ArrayList<>();
            int n = jobList.size();
            for (int i = 0; i < n; i++) {
                BackgroundJob job = jobList.get(i);
                char marker = ' ';
                if (i == n - 1) {
                    marker = '+';
                } else if (i == n - 2) {
                    marker = '-';
                }
                boolean isAlive = job.process.isAlive();
                if (isAlive) {
                    try {
                        isAlive = !job.process.waitFor(50, java.util.concurrent.TimeUnit.MILLISECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                String status;
                String cmdDisplay;
                if (isAlive) {
                    status = "Running";
                    cmdDisplay = job.commandString + " &";
                } else {
                    status = "Done";
                    cmdDisplay = job.commandString;
                    completedJobs.add(job);
                }
                String statusField = String.format("%-24s", status);
                String line = "[" + job.jobNumber + "]" + marker + "  " + statusField + cmdDisplay;
                sb.append(line);
                if (i < n - 1) {
                    sb.append("\n");
                }
            }
            jobList.removeAll(completedJobs);
            String output = sb.toString();
            if (redirectOutput) {
                java.io.PrintWriter writer = new java.io.PrintWriter(new FileWriter(outputFile, appendOutput));
                if (!output.isEmpty()) {
                    writer.println(output);
                }
                writer.close();
            } else if (!output.isEmpty()) {
                System.out.println(output);
                System.out.flush();
            }
            if (redirectError) {
                new java.io.PrintWriter(new FileWriter(errorFile, appendError)).close();
            }
            return true;
        }
        return false;
    }

    public static void main(String[] args) throws Exception {

        enableRawMode();

        while (true) {

            reapBeforePrompt();

            System.out.print("$ ");
            System.out.flush();

            String input = readLineWithTabCompletion();

            if (input == null) {
                break;
            }

            if (input.isEmpty()) {
                continue;
            }

            String[] tokens =
                    parseInput(input);

            String outputFile = null;
            String errorFile = null;

            boolean redirectOutput = false;
            boolean redirectError = false;

            boolean appendOutput = false;
            boolean appendError = false;

            boolean runInBackground = false;

            ArrayList<String> temp =
                    new ArrayList<>();

            for (int i = 0;
                 i < tokens.length;
                 i++) {

                if (tokens[i].equals(">>")
                        || tokens[i].equals("1>>")) {

                    redirectOutput = true;
                    appendOutput = true;

                    if (i + 1 < tokens.length) {
                        outputFile =
                                tokens[i + 1];
                    }

                    break;
                }

                else if (tokens[i].equals(">")
                        || tokens[i].equals("1>")) {

                    redirectOutput = true;
                    appendOutput = false;

                    if (i + 1 < tokens.length) {
                        outputFile =
                                tokens[i + 1];
                    }

                    break;
                }

                else if (tokens[i].equals("2>>")) {

                    redirectError = true;
                    appendError = true;

                    if (i + 1 < tokens.length) {
                        errorFile =
                                tokens[i + 1];
                    }

                    break;
                }

                else if (tokens[i].equals("2>")) {

                    redirectError = true;
                    appendError = false;

                    if (i + 1 < tokens.length) {
                        errorFile =
                                tokens[i + 1];
                    }

                    break;
                }

                else if (tokens[i].equals("&")
                        && i == tokens.length - 1) {

                    runInBackground = true;
                    break;
                }

                temp.add(tokens[i]);
            }

            tokens =
                    temp.toArray(
                            new String[0]);

            if (tokens.length == 0) {
                continue;
            }

            boolean hasPipeline = false;
            for (String t : tokens) {
                if (t.equals("|")) {
                    hasPipeline = true;
                    break;
                }
            }

            if (hasPipeline) {
                ArrayList<ArrayList<String>> pipelineCommands = new ArrayList<>();
                ArrayList<String> currentCmd = new ArrayList<>();
                for (String t : tokens) {
                    if (t.equals("|")) {
                        if (!currentCmd.isEmpty()) {
                            pipelineCommands.add(currentCmd);
                            currentCmd = new ArrayList<>();
                        }
                    } else {
                        currentCmd.add(t);
                    }
                }
                if (!currentCmd.isEmpty()) {
                    pipelineCommands.add(currentCmd);
                }

                boolean pipelineHasBuiltin = false;
                for (ArrayList<String> cmdTokens : pipelineCommands) {
                    String cmdName = cmdTokens.get(0);
                    if (cmdName.equals("echo")
                            || cmdName.equals("exit")
                            || cmdName.equals("type")
                            || cmdName.equals("pwd")
                            || cmdName.equals("cd")
                            || cmdName.equals("jobs")) {
                        pipelineHasBuiltin = true;
                        break;
                    }
                }

                if (pipelineHasBuiltin) {
                    byte[] currentInput = null;
                    for (int i = 0; i < pipelineCommands.size(); i++) {
                        ArrayList<String> cmdTokens = pipelineCommands.get(i);
                        String cmdName = cmdTokens.get(0);

                        boolean isBuiltin = cmdName.equals("echo")
                                || cmdName.equals("exit")
                                || cmdName.equals("type")
                                || cmdName.equals("pwd")
                                || cmdName.equals("cd")
                                || cmdName.equals("jobs");

                        if (isBuiltin) {
                            if (i < pipelineCommands.size() - 1) {
                                java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                                java.io.PrintStream newOut = new java.io.PrintStream(baos);
                                java.io.PrintStream oldOut = System.out;
                                try {
                                    System.setOut(newOut);
                                    executeBuiltin(cmdName, cmdTokens.toArray(new String[0]), false, null, false, false, null, false);
                                } finally {
                                    System.setOut(oldOut);
                                }
                                currentInput = baos.toByteArray();
                            } else {
                                executeBuiltin(cmdName, cmdTokens.toArray(new String[0]), redirectOutput, outputFile, appendOutput, redirectError, errorFile, appendError);
                            }
                        } else {
                            File exe = findInPath(cmdName);
                            if (exe == null) {
                                System.out.println(cmdName + ": command not found");
                                break;
                            }

                            ArrayList<String> fullCmd = new ArrayList<>();
                            fullCmd.add(exe.getAbsolutePath());
                            for (int j = 1; j < cmdTokens.size(); j++) {
                                fullCmd.add(cmdTokens.get(j));
                            }

                            ProcessBuilder pb = new ProcessBuilder(fullCmd);
                            pb.directory(new File(currentDirectory));
                            pb.environment().put("PATH", System.getenv("PATH"));

                            if (i > 0) {
                                pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                            } else {
                                pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                            }

                            if (i < pipelineCommands.size() - 1) {
                                pb.redirectOutput(ProcessBuilder.Redirect.PIPE);
                            } else {
                                if (redirectOutput) {
                                    if (appendOutput) {
                                        pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outputFile)));
                                    } else {
                                        pb.redirectOutput(new File(outputFile));
                                    }
                                } else {
                                    pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                                }
                            }

                            if (redirectError) {
                                if (appendError) {
                                    pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errorFile)));
                                } else {
                                    pb.redirectError(new File(errorFile));
                                }
                            } else {
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            }

                            try {
                                Process process = pb.start();
                                if (i > 0 && currentInput != null) {
                                    try (java.io.OutputStream os = process.getOutputStream()) {
                                        os.write(currentInput);
                                        os.flush();
                                    }
                                }

                                if (i < pipelineCommands.size() - 1) {
                                    currentInput = process.getInputStream().readAllBytes();
                                }

                                process.waitFor();
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        }
                    }
                    continue;
                }

                ArrayList<ProcessBuilder> builders = new ArrayList<>();
                for (int i = 0; i < pipelineCommands.size(); i++) {
                    ArrayList<String> cmdTokens = pipelineCommands.get(i);
                    String cmdName = cmdTokens.get(0);

                    File exe = findInPath(cmdName);
                    if (exe == null) {
                        System.out.println(cmdName + ": command not found");
                        builders = null;
                        break;
                    }

                    ArrayList<String> fullCmd = new ArrayList<>();
                    fullCmd.add(exe.getAbsolutePath());
                    for (int j = 1; j < cmdTokens.size(); j++) {
                        fullCmd.add(cmdTokens.get(j));
                    }

                    ProcessBuilder pb = new ProcessBuilder(fullCmd);
                    pb.directory(new File(currentDirectory));
                    pb.environment().put("PATH", System.getenv("PATH"));

                    if (redirectError) {
                        if (appendError) {
                            pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errorFile)));
                        } else {
                            pb.redirectError(new File(errorFile));
                        }
                    } else {
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    }

                    builders.add(pb);
                }

                if (builders != null && !builders.isEmpty()) {
                    builders.get(0).redirectInput(ProcessBuilder.Redirect.INHERIT);

                    ProcessBuilder lastPb = builders.get(builders.size() - 1);
                    if (redirectOutput) {
                        if (appendOutput) {
                            lastPb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outputFile)));
                        } else {
                            lastPb.redirectOutput(new File(outputFile));
                        }
                    } else {
                        lastPb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    }

                    try {
                        java.util.List<Process> processes = ProcessBuilder.startPipeline(builders);
                        if (runInBackground) {
                            int jobNumber;
                            if (jobList.isEmpty()) {
                                jobNumber = 1;
                            } else {
                                int maxJobNumber = 0;
                                for (BackgroundJob j : jobList) {
                                    if (j.jobNumber > maxJobNumber) {
                                        maxJobNumber = j.jobNumber;
                                    }
                                }
                                jobNumber = maxJobNumber + 1;
                            }

                            StringBuilder cmdBuilder = new StringBuilder();
                            for (int i = 0; i < tokens.length; i++) {
                                if (i > 0) cmdBuilder.append(" ");
                                cmdBuilder.append(tokens[i]);
                            }

                            Process lastProcess = processes.get(processes.size() - 1);
                            BackgroundJob job = new BackgroundJob(jobNumber, lastProcess.pid(), cmdBuilder.toString(), lastProcess);
                            jobList.add(job);

                            System.out.println("[" + jobNumber + "] " + lastProcess.pid());
                            System.out.flush();
                        } else {
                            processes.get(processes.size() - 1).waitFor();
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
                continue;
            }

            String command = tokens[0];

            boolean ranBuiltin = executeBuiltin(command, tokens, redirectOutput, outputFile, appendOutput, redirectError, errorFile, appendError);
            if (!ranBuiltin) {
                File exe = findInPath(command);

                if (exe == null) {
                    System.out.println(command + ": command not found");
                    continue;
                }

                try {
                    ArrayList<String> commandList = new ArrayList<>();
                    commandList.add(command);

                    for (int i = 1; i < tokens.length; i++) {
                        commandList.add(tokens[i]);
                    }

                    ProcessBuilder pb = new ProcessBuilder(commandList);
                    pb.directory(new File(currentDirectory));
                    pb.environment().put("PATH", System.getenv("PATH"));

                    if (redirectOutput) {
                        if (appendOutput) {
                            pb.redirectOutput(ProcessBuilder.Redirect.appendTo(new File(outputFile)));
                        } else {
                            pb.redirectOutput(new File(outputFile));
                        }
                        pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                    }
                    else if (redirectError) {
                        if (appendError) {
                            pb.redirectError(ProcessBuilder.Redirect.appendTo(new File(errorFile)));
                        } else {
                            pb.redirectError(new File(errorFile));
                        }
                        pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                    }
                    else {
                        pb.inheritIO();
                    }

                    Process process = pb.start();

                    if (runInBackground) {
                         int jobNumber;
                         if (jobList.isEmpty()) {
                             jobNumber = 1;
                         } else {
                             int maxJobNumber = 0;
                             for (BackgroundJob j : jobList) {
                                 if (j.jobNumber > maxJobNumber) {
                                     maxJobNumber = j.jobNumber;
                                 }
                             }
                             jobNumber = maxJobNumber + 1;
                         }

                         StringBuilder cmdBuilder = new StringBuilder();
                         cmdBuilder.append(command);
                         for (int i = 1; i < tokens.length; i++) {
                             cmdBuilder.append(" ").append(tokens[i]);
                         }

                         BackgroundJob job = new BackgroundJob(jobNumber, process.pid(), cmdBuilder.toString(), process);
                         jobList.add(job);

                         System.out.println("[" + jobNumber + "] " + process.pid());
                         System.out.flush();
                     }
                    else {
                        process.waitFor();
                    }

                }
                catch (Exception e) {
                    System.out.println(command + ": command not found");
                }
            }
        }

        disableRawMode();
    }
}
