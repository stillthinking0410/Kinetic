#pragma once

#include <cstddef>
#include <deque>
#include <optional>
#include <string>

namespace kinetic {

struct Anomaly {
  double processingTime;
  double mean;
  double threshold;
  std::string severity;
};

class AnomalyDetector {
 public:
  AnomalyDetector(std::size_t windowSize, double standardDeviationMultiplier);
  std::optional<Anomaly> detect(double processingTime);

 private:
  std::size_t windowSize_;
  double standardDeviationMultiplier_;
  std::deque<double> processingTimes_;
};

}  // namespace kinetic
