package com.fss.core;

import java.io.*;
import java.util.Properties;

public class Config {
    public static int PORT = 4000;
    public static String ADMIN_PASSWORD = "admin";
    public static String GUEST_PASSWORD = "guest";
    public static String SHARED_DIRECTORY = "."; // Default is current directory
    
    public static final int MAX_FAILED_ATTEMPTS = 3;
    private static final String CONFIG_FILE = "fss_config.properties";

    public static void load() {
        File f = new File(CONFIG_FILE);
        if (f.exists()) {
            try (FileInputStream fis = new FileInputStream(f)) {
                Properties props = new Properties();
                props.load(fis);
                ADMIN_PASSWORD = props.getProperty("admin_password", ADMIN_PASSWORD);
                GUEST_PASSWORD = props.getProperty("guest_password", GUEST_PASSWORD);
                SHARED_DIRECTORY = props.getProperty("shared_directory", SHARED_DIRECTORY);
                PORT = Integer.parseInt(props.getProperty("port", String.valueOf(PORT)));
            } catch (Exception e) {
                System.out.println("\u001B[31mFailed to load config: " + e.getMessage() + "\u001B[0m");
            }
        }
    }

    public static void save() {
        try (FileOutputStream fos = new FileOutputStream(CONFIG_FILE)) {
            Properties props = new Properties();
            props.setProperty("admin_password", ADMIN_PASSWORD);
            props.setProperty("guest_password", GUEST_PASSWORD);
            props.setProperty("shared_directory", SHARED_DIRECTORY);
            props.setProperty("port", String.valueOf(PORT));
            props.store(fos, "FSS Configuration");
        } catch (Exception e) {
            System.out.println("\u001B[31mFailed to save config: " + e.getMessage() + "\u001B[0m");
        }
    }
}
