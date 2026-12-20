package com.kineticai.events;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EventRepository {
  private final JdbcTemplate jdbc;

  public EventRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void create(String sensorId, double value, String type) {
    jdbc.update(
        "INSERT INTO \"Event\" (\"sensorId\", \"value\", \"type\") VALUES (?, ?, ?)",
        sensorId,
        value,
        type);
  }

  public List<EventRecord> findRecent(int limit) {
    return jdbc.query(
        "SELECT \"id\", \"sensorId\", \"value\", \"type\", \"created_at\" "
            + "FROM \"Event\" ORDER BY \"created_at\" DESC LIMIT ?",
        (result, row) ->
            new EventRecord(
                result.getLong("id"),
                result.getString("sensorId"),
                result.getDouble("value"),
                result.getString("type"),
                result.getTimestamp("created_at").toInstant().toString()),
        limit);
  }
}
