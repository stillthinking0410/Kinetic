#include "anomaly_detector.hpp"

#include <cmath>
#include <iostream>
#include <stdexcept>

namespace {
void require(bool condition, const char* message) {
  if (!condition) {
    throw std::runtime_error(message);
  }
}
}  // namespace

int main() {
  try {
    kinetic::AnomalyDetector detector(3, 1.0);
    require(!detector.detect(10.0).has_value(),
            "warm-up should not produce an anomaly");
    auto anomaly = detector.detect(20.0);
    require(anomaly.has_value(), "expected spike to produce an anomaly");
    require(std::abs(anomaly->mean - 40.0 / 3.0) < 1e-9,
            "mean should match source rolling window");
    require(anomaly->severity == "MEDIUM", "expected medium severity");

    kinetic::AnomalyDetector highDetector(15, 1.0);
    for (int i = 0; i < 7; ++i) {
      require(!highDetector.detect(10.0).has_value(),
              "normal warm-up should not alert");
    }
    auto high = highDetector.detect(100.0);
    require(high.has_value() && high->severity == "HIGH",
            "expected high severity for a large spike");

    bool rejected = false;
    try {
      kinetic::AnomalyDetector invalid(0, 1.0);
    } catch (const std::invalid_argument&) {
      rejected = true;
    }
    require(rejected, "invalid window configuration must be rejected");
    return 0;
  } catch (const std::exception& exception) {
    std::cerr << exception.what() << '\n';
    return 1;
  }
}
