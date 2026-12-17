package ru.unet_app.unetclass.presentation;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;

import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Probe that runs in the test APK (separate UID) and reports whether the granted content URI
 * can be read. Written in Java so the test APK process does not depend on Kotlin runtime
 * classes when it is launched as a separate application.
 */
public class GrantProbeActivity extends Activity {
    static final String RESULT_FILE = "grant-result.txt";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        StringBuilder report = new StringBuilder();
        Uri uri = getIntent().getData();
        if (uri == null) {
            report.append("uri=missing");
        } else {
            report.append("read=").append(read(uri)).append('\n');
            report.append("write=").append(write(uri)).append('\n');
            report.append("sibling=").append(readSibling(uri));
        }
        try {
            FileWriter writer = new FileWriter(new File(getFilesDir(), RESULT_FILE));
            writer.write(report.toString());
            writer.close();
        } catch (Exception ignored) {
        }
        finish();
    }

    private String read(Uri uri) {
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream == null) return "error:null";
            byte[] buffer = new byte[16];
            while (stream.read(buffer) >= 0) {
                // Drain the stream so a provider failure is observed, not just open success.
            }
            stream.close();
            return "ok";
        } catch (SecurityException e) {
            return "denied";
        } catch (Exception e) {
            return "error:" + e.getClass().getSimpleName();
        }
    }

    private String write(Uri uri) {
        try {
            OutputStream stream = getContentResolver().openOutputStream(uri);
            if (stream == null) return "error:null";
            stream.write(1);
            stream.close();
            return "ok";
        } catch (SecurityException e) {
            return "denied";
        } catch (Exception e) {
            return "error:" + e.getClass().getSimpleName();
        }
    }

    private String readSibling(Uri uri) {
        try {
            Uri sibling = Uri.parse(uri.toString().replace("united_mask.png", "mitochondria_prediction.png"));
            InputStream stream = getContentResolver().openInputStream(sibling);
            if (stream == null) return "error:null";
            byte[] buffer = new byte[16];
            while (stream.read(buffer) >= 0) {
                // Drain.
            }
            stream.close();
            return "ok";
        } catch (SecurityException e) {
            return "denied";
        } catch (Exception e) {
            return "error:" + e.getClass().getSimpleName();
        }
    }
}
