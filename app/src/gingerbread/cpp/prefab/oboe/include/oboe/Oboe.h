// Minimal stand-in for Google's oboe (which needs API 16) on OpenSL ES (API 9).
// Implements only the subset used by mmapi_common / mmapi_eas / mmapi_tsf.
#ifndef OBOE_COMPAT_OBOE_H
#define OBOE_COMPAT_OBOE_H

#include <cmath>   // float_t: the real oboe header brings it in
#include <cstdint>
#include <memory>

namespace oboe {
    enum class Result : int32_t {
        OK = 0,
        ErrorBase = -900,
        ErrorDisconnected = -899,
        ErrorIllegalArgument = -898,
        ErrorInternal = -896,
        ErrorInvalidState = -895,
        ErrorUnavailable = -880,
    };

    // same order as oboe: callers compare states with < and >
    enum class StreamState : int32_t {
        Uninitialized = 0, Unknown, Open, Starting, Started, Pausing, Paused,
        Flushing, Flushed, Stopping, Stopped, Closing, Closed, Disconnected,
    };

    enum class DataCallbackResult : int32_t { Continue, Stop };
    enum class Direction : int32_t { Output, Input };
    enum class PerformanceMode : int32_t { None = 10, PowerSaving, LowLatency };
    enum class SharingMode : int32_t { Exclusive, Shared };
    enum class AudioFormat : int32_t { Invalid = -1, Unspecified = 0, I16, Float };

    const char *convertToText(Result result);

    class AudioStream;

    class AudioStreamCallback {
    public:
        virtual ~AudioStreamCallback() = default;
        virtual DataCallbackResult onAudioReady(AudioStream *stream, void *audioData, int32_t numFrames) = 0;
        virtual void onErrorBeforeClose(AudioStream *, Result) {}
        virtual void onErrorAfterClose(AudioStream *, Result) {}
    };

    struct StreamConfig {
        AudioFormat format = AudioFormat::I16;
        int32_t channelCount = 2;
        int32_t sampleRate = 0;
        int32_t framesPerCallback = 0;
        AudioStreamCallback *callback = nullptr;
    };

    class AudioStream {
    public:
        virtual ~AudioStream() = default;
        virtual Result start() = 0;
        virtual Result pause() = 0;
        virtual Result stop() = 0;
        virtual Result close() = 0;
        Result requestStart() { return start(); }
        virtual StreamState getState() = 0;
        int32_t getSampleRate() const { return config.sampleRate; }
        int32_t getChannelCount() const { return config.channelCount; }
        AudioFormat getFormat() const { return config.format; }
    protected:
        StreamConfig config;
    };

    class AudioStreamBuilder {
    public:
        AudioStreamBuilder *setDirection(Direction) { return this; }
        AudioStreamBuilder *setPerformanceMode(PerformanceMode) { return this; }
        AudioStreamBuilder *setSharingMode(SharingMode) { return this; }
        AudioStreamBuilder *setFormatConversionAllowed(bool) { return this; }
        AudioStreamBuilder *setFormat(AudioFormat f) { config.format = f; return this; }
        AudioStreamBuilder *setChannelCount(int32_t c) { config.channelCount = c; return this; }
        AudioStreamBuilder *setSampleRate(int32_t r) { config.sampleRate = r; return this; }
        AudioStreamBuilder *setFramesPerDataCallback(int32_t n) { config.framesPerCallback = n; return this; }
        AudioStreamBuilder *setCallback(AudioStreamCallback *cb) { config.callback = cb; return this; }
        Result openStream(std::shared_ptr<AudioStream> &stream);
    private:
        StreamConfig config;
    };
} // namespace oboe

#endif // OBOE_COMPAT_OBOE_H
