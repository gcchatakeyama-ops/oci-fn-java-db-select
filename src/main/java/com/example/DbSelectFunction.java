package com.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import oracle.ucp.jdbc.PoolDataSource;
import oracle.ucp.jdbc.PoolDataSourceFactory;

import java.sql.*;
import java.util.*;

public class DbSelectFunction {
    private static volatile PoolDataSource pds;
    private static final Object initLock = new Object();
    private static final ObjectMapper om = new ObjectMapper();

    // 入力は使わず固定SQL実行（必要に応じて後で拡張）
    public String handleRequest(String input) throws Exception {
        ensurePool();

        final String sql =
            "SELECT department_id, department_name, manager_id, location_id " +
            "FROM departments " +
            "FETCH FIRST 10 ROWS ONLY";

        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection conn = pds.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            ResultSetMetaData md = rs.getMetaData();
            int cols = md.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= cols; i++) {
                    row.put(md.getColumnLabel(i), rs.getObject(i));
                }
                rows.add(row);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", rows.size());
        result.put("data", rows);
        return om.writeValueAsString(result);
    }

    private static void ensurePool() throws Exception {
        if (pds != null) return;
        synchronized (initLock) {
            if (pds != null) return;

            String url  = getenvOrThrow("DB_URL");   // e.g. jdbc:oracle:thin:@//10.0.1.25:1521/ORCLPDB1
            String user = getenvOrThrow("DB_USER");
            String pass = getenvOrThrow("DB_PASSWORD");

            PoolDataSource pool = PoolDataSourceFactory.getPoolDataSource();
            pool.setConnectionFactoryClassName("oracle.jdbc.pool.OracleDataSource");
            pool.setURL(url);
            pool.setUser(user);
            pool.setPassword(pass);

            // プール設定（ワークロードに合わせて調整）
            pool.setInitialPoolSize(1);
            pool.setMinPoolSize(1);
            pool.setMaxPoolSize(5);
            pool.setTimeoutCheckInterval(60);
            pool.setInactiveConnectionTimeout(300);

            // 疎通チェック
            try (Connection c = pool.getConnection()) {
                // no-op
            }

            pds = pool;
        }
    }

    private static String getenvOrThrow(String key) {
        String v = System.getenv(key);
        if (v == null || v.isEmpty()) {
            throw new IllegalStateException("Missing environment variable: " + key);
        }
        return v;
    }
}
