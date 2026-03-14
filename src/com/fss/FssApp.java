package com.fss;

import com.fss.server.FssWebServer;
import com.fss.core.Config;

import java.io.File;
import java.util.Scanner;

public class FssApp {

    private static final String APP_NAME = "\u001B[36mFILE SHARING SYSTEM (FSS) v3.0 - Pro Edition\u001B[0m";

    private static final String DEVELOPER = "\u001B[36mB Jashwanth Sai\u001B[0m";

    private static FssWebServer server;

    public static void main(String[] args) {

        Config.load();

        Scanner sc = new Scanner(System.in, "UTF-8");

        showBanner();

        while (true) {

            System.out.print("\u001B[36m[FSS-v3] -> \u001B[0m");

            String cmd = sc.nextLine().trim().toLowerCase();

            switch (cmd) {

                case "start":
                    startServer();
                    break;

                case "stop":
                    stopServer();
                    break;

                case "status":
                    printStatus();
                    break;

                case "exit":
                    shutdown(sc);
                    return;

                case "help":
                case "--help":
                    printHelp();
                    break;

                case "set admin":
                    setAdminPassword(sc);
                    break;

                case "set guest":
                    setGuestPassword(sc);
                    break;

                case "set dir":
                    setDirectory(sc);
                    break;

                case "about":
                    showAbout();
                    break;

                case "clear":
                    clearConsole();
                    break;

                default:
                    if (!cmd.isEmpty())
                        System.out.println("\u001B[31mUnknown command. Type 'help' to see commands.\u001B[0m");
            }
        }
    }

    /* ---------------- SERVER CONTROL ---------------- */

    private static void startServer() {

        if (server != null) {
            System.out.println("\u001B[33mServer already running.\u001B[0m");
            return;
        }

        try {

            server = new FssWebServer();
            server.start();

            System.out.println("\u001B[32mServer started successfully.\u001B[0m");

        } catch (Exception e) {

            System.out.println("\u001B[31mFailed to start server: " + e.getMessage() + "\u001B[0m");
            server = null;

        }
    }

    private static void stopServer() {

        if (server == null) {
            System.out.println("\u001B[33mServer is not running.\u001B[0m");
            return;
        }

        server.stop();
        server = null;

        System.out.println("\u001B[32mServer stopped.\u001B[0m");
    }

    private static void printStatus() {

        if (server == null) {
            System.out.println("\u001B[33mServer status: STOPPED\u001B[0m");
        } else {
            System.out.println("\u001B[32mServer status: RUNNING\u001B[0m");
        }

        System.out.println("Shared Directory : " + Config.SHARED_DIRECTORY);
        System.out.println("Admin Password   : " + Config.ADMIN_PASSWORD);
        System.out.println("Guest Password   : " + Config.GUEST_PASSWORD);
    }

    private static void shutdown(Scanner sc) {

        if (server != null) {
            server.stop();
        }

        System.out.println("\u001B[32mExiting FSS. Goodbye! 👋\u001B[0m");

        sc.close();
    }

    /* ---------------- CONFIG COMMANDS ---------------- */

    private static void setAdminPassword(Scanner sc) {

        System.out.print("Enter new ADMIN password: ");

        String pass = sc.nextLine();

        if (pass.isEmpty()) {
            System.out.println("\u001B[31mPassword cannot be empty.\u001B[0m");
            return;
        }

        Config.ADMIN_PASSWORD = pass;
        Config.save();

        System.out.println("\u001B[32mAdmin password updated.\u001B[0m");
    }

    private static void setGuestPassword(Scanner sc) {

        System.out.print("Enter new GUEST password: ");

        String pass = sc.nextLine();

        if (pass.isEmpty()) {
            System.out.println("\u001B[31mPassword cannot be empty.\u001B[0m");
            return;
        }

        Config.GUEST_PASSWORD = pass;
        Config.save();

        System.out.println("\u001B[32mGuest password updated.\u001B[0m");
    }

    private static void setDirectory(Scanner sc) {

        System.out.print("Enter directory to share: ");

        String dir = sc.nextLine();

        File f = new File(dir);

        if (!f.exists() || !f.isDirectory()) {
            System.out.println("\u001B[31mInvalid directory.\u001B[0m");
            return;
        }

        Config.SHARED_DIRECTORY = dir;
        Config.save();

        System.out.println("\u001B[32mShared directory updated.\u001B[0m");
    }

    /* ---------------- UI / CONSOLE ---------------- */

    private static void showBanner() {

        System.out.println("\u001B[36m");
        System.out.println(" ███████╗███████╗███████╗");
        System.out.println(" ██╔════╝██╔════╝██╔════╝");
        System.out.println(" █████╗  ███████╗███████╗");
        System.out.println(" ██╔══╝  ╚════██║╚════██║");
        System.out.println(" ██║     ███████║███████║");
        System.out.println(" ╚═╝     ╚══════╝╚══════╝");
        System.out.println("\u001B[0m");

        System.out.println(APP_NAME);
        System.out.println("Developer: " + DEVELOPER);

        System.out.println("\nType 'help' to view available commands.\n");
    }

    private static void printHelp() {

        System.out.println("\u001B[32mAvailable Commands:\u001B[0m");

        System.out.println(" start       -> Start the FSS web server");
        System.out.println(" stop        -> Stop the server");
        System.out.println(" status      -> Show server status");
        System.out.println(" set admin   -> Change Admin password");
        System.out.println(" set guest   -> Change Guest password");
        System.out.println(" set dir     -> Change shared directory");
        System.out.println(" clear       -> Clear terminal");
        System.out.println(" about       -> Show developer info");
        System.out.println(" help        -> Show help");
        System.out.println(" exit        -> Exit FSS");
    }
    
    private static void typePrint(String text) {
        for (char c : text.toCharArray()) {
            System.out.print(c);
            try {
                Thread.sleep(8); // typing speed
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        System.out.println();
    }
    
    private static void showAbout() {

        System.out.println("\u001B[36m---------------------------------------\u001B[0m");

        typePrint("\u001B[32mFILE SHARING SYSTEM (FSS) v3.0 PRO\u001B[0m");

        System.out.println();

        typePrint("Developer : B Jashwanth Sai");
        System.out.println("Purpose   : High-speed LAN file sharing system");

        System.out.println();
        typePrint("Version FSS v3.0");
        System.out.println();
        typePrint("Features:");
        typePrint(" - Encrypted HTTPS file sharing");
        typePrint(" - Chunk-based large file uploads");
        typePrint(" - Real-time live refresh (SSE)");
        typePrint(" - Mobile and Desktop compatible UI");

        System.out.println();

        typePrint("Contact:");
        typePrint(" Email    : jashwanth.0666@gmail.com");
        typePrint(" LinkedIn : linkedin.com/in/jashwanth-sai-57601a300");

        System.out.println("\u001B[36m---------------------------------------\u001B[0m");
    }

    private static void clearConsole() {

        try {

            if (System.getProperty("os.name").contains("Windows")) {

                new ProcessBuilder("cmd", "/c", "cls")
                        .inheritIO()
                        .start()
                        .waitFor();

            } else {

                System.out.print("\033[H\033[2J");
                System.out.flush();

            }

        } catch (Exception ignored) {
        }
    }
}