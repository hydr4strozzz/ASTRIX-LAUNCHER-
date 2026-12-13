package com.astrix.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private Spinner spinnerVersions;
    private MaterialSwitch switchLowEnd;
    private TextView tvAllocatedRam;
    private TextView tvImportStatus;
    private TextView tvStatusLog;
    private String currentImportCategory = "mods";
    private final List<String> importedList = new ArrayList<>();

    private final ActivityResultLauncher<String[]> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::handlePickedFile);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        spinnerVersions = findViewById(R.id.spinnerVersions);
        switchLowEnd = findViewById(R.id.switchLowEnd);
        tvAllocatedRam = findViewById(R.id.tvAllocatedRam);
        tvImportStatus = findViewById(R.id.tvImportStatus);
        tvStatusLog = findViewById(R.id.tvStatusLog);

        Button btnImportMod = findViewById(R.id.btnImportMod);
        Button btnImportShader = findViewById(R.id.btnImportShader);
        Button btnImportResourcePack = findViewById(R.id.btnImportResourcePack);
        Button btnPlay = findViewById(R.id.btnPlay);

        String[] versions = {
                "1.21.4 (Fabric / Low-End)",
                "1.20.4 (Performance)",
                "1.19.4",
                "1.18.2",
                "1.16.5 (Legacy Low-End)"
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                versions
        );
        spinnerVersions.setAdapter(adapter);

        updateRamAllocation();
        switchLowEnd.setOnCheckedChangeListener((buttonView, isChecked) -> updateRamAllocation());

        btnImportMod.setOnClickListener(v -> openImporter("mods", new String[]{"application/java-archive", "*/*"}));
        btnImportShader.setOnClickListener(v -> openImporter("shaderpacks", new String[]{"application/zip", "*/*"}));
        btnImportResourcePack.setOnClickListener(v -> openImporter("resourcepacks", new String[]{"application/zip", "*/*"}));

        btnPlay.setOnClickListener(v -> {
            String selectedVersion = String.valueOf(spinnerVersions.getSelectedItem());
            boolean lowEnd = switchLowEnd.isChecked();
            tvStatusLog.setText("Preparing " + selectedVersion + " | Low-End Boost: " + (lowEnd ? "ON" : "OFF"));
        });
    }

    private void updateRamAllocation() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
        if (am != null) {
            am.getMemoryInfo(memInfo);
        }
        long totalMb = memInfo.totalMem / (1024 * 1024);
        int recommendedMb;
        if (switchLowEnd.isChecked()) {
            recommendedMb = (int) Math.max(1024, Math.min(2048, totalMb / 3));
        } else {
            recommendedMb = (int) Math.max(1536, Math.min(4096, totalMb / 2));
        }
        tvAllocatedRam.setText("Allocated RAM: " + recommendedMb + " MB (Device RAM: " + totalMb + " MB)");
    }

    private void openImporter(String category, String[] mimeTypes) {
        currentImportCategory = category;
        filePickerLauncher.launch(mimeTypes);
    }

    private void handlePickedFile(Uri uri) {
        if (uri == null) {
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }

        String fileName = queryFileName(uri);
        File targetDir = new File(getExternalFilesDir(null), "minecraft/" + currentImportCategory);
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            tvStatusLog.setText("Failed to create folder: " + currentImportCategory);
            return;
        }

        File destFile = new File(targetDir, fileName);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(destFile)) {
            if (in == null) {
                tvStatusLog.setText("Unable to read selected file.");
                return;
            }
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = in.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }
            out.flush();
            importedList.add(currentImportCategory + "/" + fileName);
            tvImportStatus.setText("Imported (" + importedList.size() + "): " + String.join(", ", importedList));
            tvStatusLog.setText("Saved to " + destFile.getAbsolutePath());
        } catch (Exception e) {
            tvStatusLog.setText("Import error: " + e.getMessage());
        }
    }

    private String queryFileName(Uri uri) {
        String name = "imported_file";
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String displayName = cursor.getString(idx);
                    if (displayName != null && !displayName.trim().isEmpty()) {
                        name = displayName.trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return name;
    }
}
