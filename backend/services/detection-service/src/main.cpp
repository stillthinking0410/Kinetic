#include <librdkafka/rdkafka.h>

#include <atomic>
#include <chrono>
#include <cmath>
#include <csignal>
#include <cstdlib>
#include <ctime>
#include <iomanip>
#include <iostream>
#include <memory>
#include <nlohmann/json.hpp>
#include <sstream>
#include <stdexcept>
#include <string>

#include "anomaly_detector.hpp"

namespace {

volatile std::sig_atomic_t running = 1;
std::atomic<bool> deliveryFailed = false;

void stop(int) { running = 0; }

void deliveryReport(rd_kafka_t*, const rd_kafka_message_t* message, void*) {
  if (message->err != RD_KAFKA_RESP_ERR_NO_ERROR) {
    deliveryFailed = true;
    std::cerr << "Kafka alert delivery failed: "
              << rd_kafka_message_errstr(message) << '\n';
  }
}

std::string requiredEnvironment(const char* name) {
  const char* value = std::getenv(name);
  if (value == nullptr || *value == '\0') {
    throw std::runtime_error(
        std::string("Missing required environment variable: ") + name);
  }
  return value;
}

std::string environmentOr(const char* name, const char* fallback) {
  const char* value = std::getenv(name);
  return value != nullptr && *value != '\0' ? value : fallback;
}

std::size_t windowSize() {
  const std::string value = requiredEnvironment("WINDOW_SIZE");
  std::size_t end = 0;
  const auto parsed = std::stoull(value, &end);
  if (end != value.size() || parsed == 0 || value.front() == '-') {
    throw std::runtime_error("WINDOW_SIZE must be a positive integer");
  }
  return static_cast<std::size_t>(parsed);
}

double multiplier() {
  const std::string value = requiredEnvironment("ANOMALY_STD_MULTIPLIER");
  std::size_t end = 0;
  const double parsed = std::stod(value, &end);
  if (end != value.size() || !std::isfinite(parsed)) {
    throw std::runtime_error("ANOMALY_STD_MULTIPLIER must be finite");
  }
  return parsed;
}

std::string timestamp() {
  const auto now = std::chrono::system_clock::now();
  const auto seconds = std::chrono::system_clock::to_time_t(now);
  const auto millis = std::chrono::duration_cast<std::chrono::milliseconds>(
                          now.time_since_epoch())
                          .count() %
                      1000;
  std::tm utc{};
  if (gmtime_r(&seconds, &utc) == nullptr) {
    throw std::runtime_error("Could not format alert timestamp");
  }
  std::ostringstream result;
  result << std::put_time(&utc, "%Y-%m-%dT%H:%M:%S") << '.' << std::setfill('0')
         << std::setw(3) << millis << 'Z';
  return result.str();
}

void configure(rd_kafka_conf_t* config, const char* name,
               const std::string& value) {
  char error[512];
  if (rd_kafka_conf_set(config, name, value.c_str(), error, sizeof(error)) !=
      RD_KAFKA_CONF_OK) {
    throw std::runtime_error(std::string("Invalid Kafka configuration: ") +
                             error);
  }
}

using KafkaHandle = std::unique_ptr<rd_kafka_t, decltype(&rd_kafka_destroy)>;
using Message =
    std::unique_ptr<rd_kafka_message_t, decltype(&rd_kafka_message_destroy)>;

KafkaHandle createKafka(rd_kafka_type_t type, const std::string& brokers,
                        const std::string& group) {
  std::unique_ptr<rd_kafka_conf_t, decltype(&rd_kafka_conf_destroy)> config(
      rd_kafka_conf_new(), &rd_kafka_conf_destroy);
  configure(config.get(), "bootstrap.servers", brokers);
  if (type == RD_KAFKA_CONSUMER) {
    configure(config.get(), "group.id", group);
    configure(config.get(), "enable.auto.commit", "false");
    configure(config.get(), "auto.offset.reset", "earliest");
  } else {
    rd_kafka_conf_set_dr_msg_cb(config.get(), deliveryReport);
  }
  char error[512];
  rd_kafka_t* handle = rd_kafka_new(type, config.get(), error, sizeof(error));
  if (handle == nullptr) {
    throw std::runtime_error(std::string("Kafka initialization failed: ") +
                             error);
  }
  config.release();
  return KafkaHandle(handle, &rd_kafka_destroy);
}

void publishAlert(rd_kafka_t* producer, const std::string& topic,
                  const kinetic::Anomaly& anomaly) {
  std::string payload =
      nlohmann::json{{"type", "LATENCY_ANOMALY"},
                     {"processingTime", anomaly.processingTime},
                     {"mean", anomaly.mean},
                     {"threshold", anomaly.threshold},
                     {"severity", anomaly.severity},
                     {"timestamp", timestamp()}}
          .dump();
  deliveryFailed = false;
  const auto error = rd_kafka_producev(
      producer, RD_KAFKA_V_TOPIC(topic.c_str()),
      RD_KAFKA_V_MSGFLAGS(RD_KAFKA_MSG_F_COPY),
      RD_KAFKA_V_VALUE(payload.data(), payload.size()), RD_KAFKA_V_END);
  if (error != RD_KAFKA_RESP_ERR_NO_ERROR) {
    throw std::runtime_error(std::string("Could not queue alert: ") +
                             rd_kafka_err2str(error));
  }
  if (rd_kafka_flush(producer, 10000) != RD_KAFKA_RESP_ERR_NO_ERROR ||
      deliveryFailed) {
    throw std::runtime_error("Could not deliver alert to Kafka");
  }
}

}  // namespace

int main() {
  try {
    std::signal(SIGINT, stop);
    std::signal(SIGTERM, stop);
    kinetic::AnomalyDetector detector(windowSize(), multiplier());
    const std::string brokers =
        environmentOr("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092");
    const std::string processingTopic =
        environmentOr("PROCESSING_TOPIC", "processing-times");
    const std::string alertsTopic = environmentOr("ALERTS_TOPIC", "alerts");
    auto producer = createKafka(RD_KAFKA_PRODUCER, brokers, "");
    auto consumer =
        createKafka(RD_KAFKA_CONSUMER, brokers,
                    environmentOr("DETECTION_GROUP_NAME", "detection-group"));
    auto error = rd_kafka_poll_set_consumer(consumer.get());
    if (error != RD_KAFKA_RESP_ERR_NO_ERROR) {
      throw std::runtime_error(std::string("Kafka consumer setup failed: ") +
                               rd_kafka_err2str(error));
    }
    std::unique_ptr<rd_kafka_topic_partition_list_t,
                    decltype(&rd_kafka_topic_partition_list_destroy)>
        topics(rd_kafka_topic_partition_list_new(1),
               &rd_kafka_topic_partition_list_destroy);
    rd_kafka_topic_partition_list_add(topics.get(), processingTopic.c_str(),
                                      RD_KAFKA_PARTITION_UA);
    error = rd_kafka_subscribe(consumer.get(), topics.get());
    if (error != RD_KAFKA_RESP_ERR_NO_ERROR) {
      throw std::runtime_error(std::string("Kafka subscription failed: ") +
                               rd_kafka_err2str(error));
    }

    while (running) {
      Message message(rd_kafka_consumer_poll(consumer.get(), 1000),
                      &rd_kafka_message_destroy);
      if (!message) {
        continue;
      }
      if (message->err == RD_KAFKA_RESP_ERR__PARTITION_EOF) {
        continue;
      }
      if (message->err != RD_KAFKA_RESP_ERR_NO_ERROR) {
        throw std::runtime_error(std::string("Kafka consumer failed: ") +
                                 rd_kafka_message_errstr(message.get()));
      }
      if (message->payload == nullptr) {
        throw std::runtime_error(
            "Kafka processing-time message has no payload");
      }
      const auto payload = nlohmann::json::parse(
          static_cast<const char*>(message->payload),
          static_cast<const char*>(message->payload) + message->len);
      const auto anomaly =
          detector.detect(payload.at("processingTime").get<double>());
      if (anomaly) {
        publishAlert(producer.get(), alertsTopic, *anomaly);
      }
      error = rd_kafka_commit_message(consumer.get(), message.get(), 0);
      if (error != RD_KAFKA_RESP_ERR_NO_ERROR) {
        throw std::runtime_error(std::string("Kafka commit failed: ") +
                                 rd_kafka_err2str(error));
      }
    }
    error = rd_kafka_consumer_close(consumer.get());
    if (error != RD_KAFKA_RESP_ERR_NO_ERROR) {
      throw std::runtime_error(std::string("Kafka consumer close failed: ") +
                               rd_kafka_err2str(error));
    }
    return 0;
  } catch (const std::exception& exception) {
    std::cerr << "Detection service failed: " << exception.what() << '\n';
    return 1;
  }
}
