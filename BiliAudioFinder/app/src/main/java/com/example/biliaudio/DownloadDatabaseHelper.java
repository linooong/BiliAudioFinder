package com.example.biliaudio;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** V14 database schema. New database only; migrations must be explicit and non-destructive. */
public final class DownloadDatabaseHelper extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "bili_audio_v14.db";
    public static final int DATABASE_VERSION = 3;
    public static final String TASKS = "download_tasks";
    public static final String SEGMENTS = "download_segments";
    public static final String EVENTS = "download_events";
    public static final String MEDIA_JOBS = "media_jobs";

    public DownloadDatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS download_tasks ( task_id TEXT PRIMARY KEY, bvid TEXT, title TEXT NOT NULL DEFAULT '', audio_id TEXT, mpd_url TEXT, manifest_hash TEXT, status TEXT NOT NULL DEFAULT 'CREATED' CHECK(status IN ('CREATED','RESOLVING','QUEUED','DOWNLOADING','PAUSING','PAUSED','RETRY_WAIT','VERIFYING','MERGING','CONVERTING','RECOVERING','COMPLETED','FAILED','CANCELLED')), desired_state TEXT NOT NULL DEFAULT 'RUN' CHECK(desired_state IN ('RUN','PAUSE','CANCEL')), total_segments INTEGER NOT NULL DEFAULT 0 CHECK(total_segments>=0), verified_segments INTEGER NOT NULL DEFAULT 0 CHECK(verified_segments>=0), downloaded_bytes INTEGER NOT NULL DEFAULT 0 CHECK(downloaded_bytes>=0), expected_bytes INTEGER CHECK(expected_bytes IS NULL OR expected_bytes>=0), output_path TEXT, output_format TEXT NOT NULL DEFAULT 'm4a', priority INTEGER NOT NULL DEFAULT 0, retry_count INTEGER NOT NULL DEFAULT 0 CHECK(retry_count>=0), next_retry_at INTEGER, lease_owner TEXT, lease_expires_at INTEGER, error_code TEXT, error_message TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, completed_at INTEGER, CHECK(verified_segments<=total_segments) )");
        db.execSQL("CREATE TABLE IF NOT EXISTS download_segments ( segment_id INTEGER PRIMARY KEY AUTOINCREMENT, task_id TEXT NOT NULL REFERENCES download_tasks(task_id) ON DELETE CASCADE, segment_index INTEGER NOT NULL CHECK(segment_index>=0), segment_kind TEXT NOT NULL CHECK(segment_kind IN ('INIT','MEDIA')), representation_id TEXT NOT NULL, period_index INTEGER NOT NULL DEFAULT 0 CHECK(period_index>=0), timeline_time INTEGER, timeline_duration INTEGER, url TEXT NOT NULL, url_expires_at INTEGER, temp_path TEXT NOT NULL, final_path TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','DOWNLOADING','PAUSED','RETRY_WAIT','DOWNLOADED','VERIFIED','FAILED','CANCELLED')), downloaded_bytes INTEGER NOT NULL DEFAULT 0 CHECK(downloaded_bytes>=0), expected_bytes INTEGER CHECK(expected_bytes IS NULL OR expected_bytes>=0), etag TEXT, last_modified TEXT, sha256_expected TEXT, sha256_actual TEXT, retry_count INTEGER NOT NULL DEFAULT 0 CHECK(retry_count>=0), next_retry_at INTEGER, last_http_status INTEGER, error_code TEXT, error_message TEXT, verified_at INTEGER, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, UNIQUE(task_id,segment_index), CHECK(segment_index<>0 OR segment_kind='INIT') )");
        db.execSQL("CREATE TABLE IF NOT EXISTS download_events ( event_id INTEGER PRIMARY KEY AUTOINCREMENT, task_id TEXT NOT NULL REFERENCES download_tasks(task_id) ON DELETE CASCADE, segment_id INTEGER REFERENCES download_segments(segment_id) ON DELETE SET NULL, event_type TEXT NOT NULL, from_state TEXT, to_state TEXT, error_code TEXT, message TEXT, details_json TEXT, created_at INTEGER NOT NULL )");
        db.execSQL("CREATE TABLE IF NOT EXISTS media_jobs ( job_id TEXT PRIMARY KEY, task_id TEXT NOT NULL REFERENCES download_tasks(task_id) ON DELETE CASCADE, job_type TEXT NOT NULL CHECK(job_type IN ('MERGE_FMP4','REMUX_M4A','TRANSCODE_MP3','VERIFY_OUTPUT')), status TEXT NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','RUNNING','PAUSED','RETRY_WAIT','COMPLETED','FAILED','CANCELLED')), input_manifest TEXT, output_path TEXT NOT NULL, temp_output_path TEXT, progress_percent INTEGER CHECK(progress_percent IS NULL OR progress_percent BETWEEN 0 AND 100), retry_count INTEGER NOT NULL DEFAULT 0 CHECK(retry_count>=0), next_retry_at INTEGER, error_code TEXT, error_message TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, completed_at INTEGER )");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_tasks_scheduler ON download_tasks(status,desired_state,next_retry_at,priority)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_segments_queue ON download_segments(task_id,status,next_retry_at,segment_index)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_events_task_time ON download_events(task_id,created_at)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_jobs_queue ON media_jobs(status,next_retry_at,task_id)");
        db.execSQL("ALTER TABLE download_tasks ADD COLUMN lease_generation INTEGER NOT NULL DEFAULT 0");
        db.execSQL("CREATE TABLE IF NOT EXISTS media_process_sessions (session_id TEXT PRIMARY KEY, job_id TEXT NOT NULL REFERENCES media_jobs(job_id) ON DELETE CASCADE, generation INTEGER NOT NULL, pid INTEGER, input_path TEXT NOT NULL, staging_path TEXT NOT NULL, state TEXT NOT NULL CHECK(state IN ('STARTING','RUNNING','STOP_REQUESTED','EXIT_CONFIRMED','EXIT_UNCONFIRMED','FINISHED')), exit_confirmed INTEGER NOT NULL DEFAULT 0, exit_reason TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_sessions_job ON media_process_sessions(job_id,state)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion == 1 && newVersion >= 2) {
            db.execSQL("ALTER TABLE download_tasks ADD COLUMN lease_generation INTEGER NOT NULL DEFAULT 0");
            oldVersion = 2;
        }
        if (oldVersion == 2 && newVersion >= 3) {
        db.execSQL("CREATE TABLE IF NOT EXISTS media_process_sessions (session_id TEXT PRIMARY KEY, job_id TEXT NOT NULL REFERENCES media_jobs(job_id) ON DELETE CASCADE, generation INTEGER NOT NULL, pid INTEGER, input_path TEXT NOT NULL, staging_path TEXT NOT NULL, state TEXT NOT NULL CHECK(state IN ('STARTING','RUNNING','STOP_REQUESTED','EXIT_CONFIRMED','EXIT_UNCONFIRMED','FINISHED')), exit_confirmed INTEGER NOT NULL DEFAULT 0, exit_reason TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_sessions_job ON media_process_sessions(job_id,state)");
            oldVersion = 3;
        }
        if (oldVersion != newVersion) throw new IllegalStateException("Unsupported migration to " + newVersion);
    }

    /** Task and event changes must commit or roll back together. */
    public void transitionTask(String taskId, String expectedStatus, String newStatus,
                               String eventType, String message, long nowMillis) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            android.content.ContentValues values = new android.content.ContentValues();
            values.put("status", newStatus);
            values.put("updated_at", nowMillis);
            int changed = db.update(TASKS, values, "task_id=? AND status=?",
                                    new String[]{taskId, expectedStatus});
            if (changed != 1) throw new IllegalStateException("Task missing or state changed: " + taskId);
            android.content.ContentValues event = new android.content.ContentValues();
            event.put("task_id", taskId);
            event.put("event_type", eventType);
            event.put("from_state", expectedStatus);
            event.put("to_state", newStatus);
            event.put("message", message);
            event.put("created_at", nowMillis);
            db.insertOrThrow(EVENTS, null, event);
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    public Cursor queryTask(String taskId) {
        return getReadableDatabase().query(TASKS, null, "task_id=?",
                new String[]{taskId}, null, null, null);
    }

    public Cursor querySegments(String taskId) {
        return getReadableDatabase().query(SEGMENTS, null, "task_id=?",
                new String[]{taskId}, null, null, "segment_index ASC");
    }
}
