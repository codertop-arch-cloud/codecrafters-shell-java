import java.io.File;
import java.util.ArrayList;
import java.util.Scanner;

public class Main {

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

    public static void main(String[] args) throws Exception {

        Scanner scanner = new Scanner(System.in);

        String currentDirectory =
                System.getProperty("user.dir");

        while (true) {

            System.out.print("$ ");
            System.out.flush();

            if (!scanner.hasNextLine()) {
                break;
            }

            String input =
                    scanner.nextLine();

            if (input.isEmpty()) {
                continue;
            }

            String[] tokens =
                    parseInput(input);

            String outputFile = null;
            String errorFile = null;

            boolean redirectOutput = false;
            boolean redirectError = false;

            ArrayList<String> temp =
                    new ArrayList<>();

            for (int i = 0;
                 i < tokens.length;
                 i++) {

                if (tokens[i].equals(">")
                        || tokens[i].equals("1>")) {

                    redirectOutput = true;

                    if (i + 1 < tokens.length) {
                        outputFile =
                                tokens[i + 1];
                    }

                    break;
                }

                else if (tokens[i].equals("2>")) {

                    redirectError = true;

                    if (i + 1 < tokens.length) {
                        errorFile =
                                tokens[i + 1];
                    }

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

            String command = tokens[0];

            // exit
            if (command.equals("exit")) {
                break;
            }

            // echo
            else if (command.equals("echo")) {

                StringBuilder sb =
                        new StringBuilder();

                for (int i = 1;
                     i < tokens.length;
                     i++) {

                    sb.append(tokens[i]);

                    if (i <
                            tokens.length - 1) {
                        sb.append(" ");
                    }
                }

                String output =
                        sb.toString();

                if (redirectOutput) {

                    java.io.PrintWriter writer =
                            new java.io.PrintWriter(
                                    outputFile);

                    writer.println(output);
                    writer.close();
                }
                else {
                    System.out.println(output);
                }

                if (redirectError) {
                    new java.io.PrintWriter(
                            errorFile).close();
                }
            }

            // pwd
            else if (command.equals("pwd")) {

                String output =
                        currentDirectory;

                if (redirectOutput) {

                    java.io.PrintWriter writer =
                            new java.io.PrintWriter(
                                    outputFile);

                    writer.println(output);
                    writer.close();
                }
                else {
                    System.out.println(output);
                }

                if (redirectError) {
                    new java.io.PrintWriter(
                            errorFile).close();
                }
            }

            // cd
            else if (command.equals("cd")) {

                if (tokens.length < 2) {
                    continue;
                }

                String path = tokens[1];
                File dir;

                if (path.equals("~")) {
                    dir = new File(
                            System.getenv(
                                    "HOME"));
                }
                else if (path.startsWith("/")) {
                    dir = new File(path);
                }
                else {
                    dir = new File(
                            currentDirectory,
                            path);
                }

                if (dir.exists()
                        && dir.isDirectory()) {

                    currentDirectory =
                            dir.getCanonicalPath();
                }
                else {
                    System.out.println(
                            "cd: " + path
                                    + ": No such file or directory");
                }
            }

            // type
            else if (command.equals("type")) {

                if (tokens.length < 2) {
                    continue;
                }

                String arg = tokens[1];
                String output;

                if (arg.equals("echo")
                        || arg.equals("exit")
                        || arg.equals("type")
                        || arg.equals("pwd")
                        || arg.equals("cd")) {

                    output =
                            arg
                                    + " is a shell builtin";
                }
                else {

                    File file =
                            findInPath(arg);

                    if (file != null) {
                        output =
                                arg
                                        + " is "
                                        + file.getAbsolutePath();
                    }
                    else {
                        output =
                                arg
                                        + ": not found";
                    }
                }

                if (redirectOutput) {

                    java.io.PrintWriter writer =
                            new java.io.PrintWriter(
                                    outputFile);

                    writer.println(output);
                    writer.close();
                }
                else {
                    System.out.println(output);
                }

                if (redirectError) {
                    new java.io.PrintWriter(
                            errorFile).close();
                }
            }

            // external commands
            else {

                File exe =
                        findInPath(command);

                if (exe == null) {
                    System.out.println(
                            command
                                    + ": command not found");
                    continue;
                }

                try {

                    ArrayList<String>
                            commandList =
                            new ArrayList<>();

                    commandList.add(
                            command);

                    for (int i = 1;
                         i < tokens.length;
                         i++) {

                        commandList.add(
                                tokens[i]);
                    }

                    ProcessBuilder pb =
                            new ProcessBuilder(
                                    commandList);

                    pb.directory(
                            new File(
                                    currentDirectory));

                    pb.environment().put(
                            "PATH",
                            System.getenv(
                                    "PATH"));

                    if (redirectOutput) {

                        pb.redirectOutput(
                                new File(
                                        outputFile));

                        pb.redirectError(
                                ProcessBuilder.Redirect.INHERIT);
                    }
                    else if (redirectError) {

                        pb.redirectError(
                                new File(
                                        errorFile));

                        pb.redirectOutput(
                                ProcessBuilder.Redirect.INHERIT);
                    }
                    else {

                        pb.inheritIO();
                    }

                    Process process =
                            pb.start();

                    process.waitFor();

                }
                catch (Exception e) {

                    System.out.println(
                            command
                                    + ": command not found");
                }
            }
        }

        scanner.close();
    }
}