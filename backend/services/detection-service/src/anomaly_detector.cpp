#include "anomaly_detector.hpp"

#include <cmath>
#include <numeric>
#include <stdexcept>

namespace kinetic {

AnomalyDetector::AnomalyDetector(std::size_t windowSize,
                                 double standardDeviationMultiplier)
    : windowSize_(windowSize),
      standardDeviationMultiplier_(standardDeviationMultiplier) {
  if (windowSize == 0 || !std::isfinite(standardDeviationMultiplier)) {
    throw std::invalid_argument(
        "window size must be positive and multiplier must be finite");
  }
}

std::optional<Anomaly> AnomalyDetector::detect(double processingTime) {
  if (!std::isfinite(processingTime)) {
    throw std::invalid_argument("processing time must be finite");
  }
  processingTimes_.push_back(processingTime);
  if (processingTimes_.size() > windowSize_) {
    processingTimes_.pop_front();
  }

  if (processingTimes_.size() < windowSize_) {
    processingTimes_.push_back(processingTime);
    return std::nullopt;
  }

  const double mean =
      std::accumulate(processingTimes_.begin(), processingTimes_.end(), 0.0) /
      static_cast<double>(processingTimes_.size());
  double variance = 0.0;
  for (double value : processingTimes_) {
    const double difference = value - mean;
    variance += difference * difference;
  }
  variance /= static_cast<double>(processingTimes_.size());
  const double standardDeviation = std::sqrt(variance);
  const double threshold =
      mean + standardDeviationMultiplier_ * standardDeviation;

  if (processingTime > threshold) {
    return Anomaly{
        processingTime, mean, threshold,
        processingTime > mean + 3.0 * standardDeviation ? "HIGH" : "MEDIUM"};
  }

  processingTimes_.push_back(processingTime);
  if (processingTimes_.size() > windowSize_) {
    processingTimes_.pop_front();
  }
  return std::nullopt;
}

}  // namespace kinetic
