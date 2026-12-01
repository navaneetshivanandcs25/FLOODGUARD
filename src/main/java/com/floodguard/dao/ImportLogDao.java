package com.floodguard.dao;

import com.floodguard.model.ImportLogRecord;
import com.floodguard.model.enums.ImportStatus;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * JDBC DAO for dataset import audit logs ({@code import_logs} table).
 */
public class ImportLogDao extends AbstractJdbcDao implements BaseDao<ImportLogRecord> {

    public ImportLogDao(DatabaseConnection db) {
        super(db);
    }

    @Override
    public Optional<ImportLogRecord> findById(long importId) {
        String sql = "SELECT * FROM import_logs WHERE import_id = ?";
        return queryOne(sql, ps -> ps.setLong(1, importId), this::mapRow,
            "Failed to find import log " + importId);
    }

    @Override
    public List<ImportLogRecord> findAll() {
        String sql = "SELECT * FROM import_logs ORDER BY imported_at DESC, import_id DESC";
        return queryList(sql, ps -> {}, this::mapRow, "Failed to list import logs");
    }

    @Override
    public long save(ImportLogRecord log) {
        String sql = """
            INSERT INTO import_logs (source_file, dataset_type, total_read, imported_count,
                duplicate_count, invalid_count, status, summary_notes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        long id = executeInsertAndGetKey(sql, ps -> bindLog(ps, log, false),
            "Failed to insert import log for " + log.getSourceFile());
        log.setImportId(id);
        return id;
    }

    @Override
    public boolean update(ImportLogRecord log) {
        String sql = """
            UPDATE import_logs
            SET source_file = ?, dataset_type = ?, total_read = ?, imported_count = ?,
                duplicate_count = ?, invalid_count = ?, status = ?, summary_notes = ?
            WHERE import_id = ?
            """;
        return executeUpdate(sql, ps -> bindLog(ps, log, true),
            "Failed to update import log " + log.getImportId()) > 0;
    }

    @Override
    public boolean deleteById(long importId) {
        String sql = "DELETE FROM import_logs WHERE import_id = ?";
        return executeUpdate(sql, ps -> ps.setLong(1, importId),
            "Failed to delete import log " + importId) > 0;
    }

    private void bindLog(PreparedStatement ps, ImportLogRecord l, boolean forUpdate) throws SQLException {
        int i = 1;
        ps.setString(i++, l.getSourceFile());
        ps.setString(i++, l.getDatasetType());
        ps.setInt(i++, l.getTotalRead());
        ps.setInt(i++, l.getImportedCount());
        ps.setInt(i++, l.getDuplicateCount());
        ps.setInt(i++, l.getInvalidCount());
        ps.setString(i++, l.getStatus().name());
        ps.setString(i++, l.getSummaryNotes());
        if (forUpdate) {
            ps.setLong(i, l.getImportId());
        }
    }

    private ImportLogRecord mapRow(ResultSet rs) throws SQLException {
        ImportLogRecord l = new ImportLogRecord();
        l.setImportId(rs.getLong("import_id"));
        l.setSourceFile(rs.getString("source_file"));
        l.setDatasetType(rs.getString("dataset_type"));
        l.setTotalRead(rs.getInt("total_read"));
        l.setImportedCount(rs.getInt("imported_count"));
        l.setDuplicateCount(rs.getInt("duplicate_count"));
        l.setInvalidCount(rs.getInt("invalid_count"));
        l.setStatus(ImportStatus.valueOf(rs.getString("status")));
        l.setSummaryNotes(rs.getString("summary_notes"));
        l.setImportedAt(getNullableInstant(rs, "imported_at"));
        return l;
    }
}
