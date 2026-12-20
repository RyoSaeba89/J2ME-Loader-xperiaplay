// OpenSL ES backend of the oboe stand-in (see include/oboe/Oboe.h).
#include <oboe/Oboe.h>

#include <SLES/OpenSLES.h>
#include <SLES/OpenSLES_Android.h>
#include <android/log.h>
#include <mutex>
#include <vector>

#define LOG_TAG "oboe-compat"
#define ALOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace oboe {
    const char *convertToText(Result result) {
        switch (result) {
            case Result::OK: return "OK";
            case Result::ErrorDisconnected: return "ErrorDisconnected";
            case Result::ErrorIllegalArgument: return "ErrorIllegalArgument";
            case Result::ErrorInternal: return "ErrorInternal";
            case Result::ErrorInvalidState: return "ErrorInvalidState";
            case Result::ErrorUnavailable: return "ErrorUnavailable";
            default: return "Error";
        }
    }

    namespace {
        constexpr int kNumBuffers = 3;
        constexpr int32_t kDefaultSampleRate = 44100;
        constexpr int32_t kDefaultFrames = 1024;

        // one engine + output mix for the whole process
        SLObjectItf engineObject = nullptr;
        SLEngineItf engine = nullptr;
        SLObjectItf outputMix = nullptr;
        std::mutex engineLock;

        bool initEngine() {
            std::lock_guard<std::mutex> lock(engineLock);
            if (engine != nullptr) {
                return true;
            }
            if (slCreateEngine(&engineObject, 0, nullptr, 0, nullptr, nullptr) != SL_RESULT_SUCCESS ||
                (*engineObject)->Realize(engineObject, SL_BOOLEAN_FALSE) != SL_RESULT_SUCCESS ||
                (*engineObject)->GetInterface(engineObject, SL_IID_ENGINE, &engine) != SL_RESULT_SUCCESS ||
                (*engine)->CreateOutputMix(engine, &outputMix, 0, nullptr, nullptr) != SL_RESULT_SUCCESS ||
                (*outputMix)->Realize(outputMix, SL_BOOLEAN_FALSE) != SL_RESULT_SUCCESS) {
                ALOGE("can't create OpenSL ES engine");
                engine = nullptr;
                return false;
            }
            return true;
        }

        int16_t toI16(float v) {
            if (v > 1.0f) v = 1.0f;
            if (v < -1.0f) v = -1.0f;
            return static_cast<int16_t>(v * 32767.0f);
        }
    } // namespace

    class OpenSLStream : public AudioStream {
    public:
        explicit OpenSLStream(const StreamConfig &cfg) {
            config = cfg;
            if (config.sampleRate <= 0) config.sampleRate = kDefaultSampleRate;
            if (config.channelCount <= 0) config.channelCount = 2;
            if (config.framesPerCallback <= 0) config.framesPerCallback = kDefaultFrames;
            if (config.format == AudioFormat::Unspecified) config.format = AudioFormat::I16;
            size_t samples = static_cast<size_t>(config.framesPerCallback) * config.channelCount;
            for (auto &b : buffers) b.resize(samples);
            if (config.format == AudioFormat::Float) floatBuffer.resize(samples);
        }

        ~OpenSLStream() override { close(); }

        Result open() {
            if (!initEngine()) return Result::ErrorUnavailable;
            SLDataLocator_AndroidSimpleBufferQueue locBq = {
                    SL_DATALOCATOR_ANDROIDSIMPLEBUFFERQUEUE, kNumBuffers};
            SLDataFormat_PCM pcm = {
                    SL_DATAFORMAT_PCM,
                    static_cast<SLuint32>(config.channelCount),
                    static_cast<SLuint32>(config.sampleRate) * 1000, // milliHertz
                    SL_PCMSAMPLEFORMAT_FIXED_16, SL_PCMSAMPLEFORMAT_FIXED_16,
                    config.channelCount == 1 ? SL_SPEAKER_FRONT_CENTER
                                             : SL_SPEAKER_FRONT_LEFT | SL_SPEAKER_FRONT_RIGHT,
                    SL_BYTEORDER_LITTLEENDIAN};
            SLDataSource source = {&locBq, &pcm};
            SLDataLocator_OutputMix locMix = {SL_DATALOCATOR_OUTPUTMIX, outputMix};
            SLDataSink sink = {&locMix, nullptr};
            const SLInterfaceID ids[] = {SL_IID_ANDROIDSIMPLEBUFFERQUEUE};
            const SLboolean req[] = {SL_BOOLEAN_TRUE};
            if ((*engine)->CreateAudioPlayer(engine, &player, &source, &sink, 1, ids, req) != SL_RESULT_SUCCESS ||
                (*player)->Realize(player, SL_BOOLEAN_FALSE) != SL_RESULT_SUCCESS ||
                (*player)->GetInterface(player, SL_IID_PLAY, &play) != SL_RESULT_SUCCESS ||
                (*player)->GetInterface(player, SL_IID_ANDROIDSIMPLEBUFFERQUEUE, &queue) != SL_RESULT_SUCCESS ||
                (*queue)->RegisterCallback(queue, onBufferDone, this) != SL_RESULT_SUCCESS) {
                ALOGE("can't create OpenSL ES player: %d Hz, %d ch", config.sampleRate, config.channelCount);
                close();
                return Result::ErrorInternal;
            }
            state = StreamState::Open;
            return Result::OK;
        }

        // SL calls that may wait for the buffer callback run without holding `mutex`,
        // which the callback takes: holding it there could deadlock.
        Result start() override {
            SLPlayItf p;
            {
                std::lock_guard<std::recursive_mutex> lock(mutex);
                if (play == nullptr) return Result::ErrorInvalidState;
                if (state == StreamState::Started) return Result::OK;
                if (state != StreamState::Paused) {
                    // prime the queue: OpenSL only calls back for enqueued buffers
                    (*queue)->Clear(queue);
                    state = StreamState::Started;
                    for (int i = 0; i < kNumBuffers && state == StreamState::Started; i++) {
                        fillAndEnqueue();
                    }
                }
                state = StreamState::Started;
                p = play;
            }
            if ((*p)->SetPlayState(p, SL_PLAYSTATE_PLAYING) != SL_RESULT_SUCCESS) {
                return Result::ErrorInternal;
            }
            return Result::OK;
        }

        Result pause() override {
            SLPlayItf p;
            {
                std::lock_guard<std::recursive_mutex> lock(mutex);
                if (play == nullptr) return Result::ErrorInvalidState;
                state = StreamState::Paused;
                p = play;
            }
            (*p)->SetPlayState(p, SL_PLAYSTATE_PAUSED);
            return Result::OK;
        }

        Result stop() override {
            SLPlayItf p;
            SLAndroidSimpleBufferQueueItf q;
            {
                std::lock_guard<std::recursive_mutex> lock(mutex);
                if (play == nullptr) return Result::OK;
                state = StreamState::Stopped;
                p = play;
                q = queue;
            }
            (*p)->SetPlayState(p, SL_PLAYSTATE_STOPPED);
            (*q)->Clear(q);
            return Result::OK;
        }

        Result close() override {
            SLObjectItf p;
            {
                std::lock_guard<std::recursive_mutex> lock(mutex);
                p = player;
                player = nullptr;
                play = nullptr;
                queue = nullptr;
                state = StreamState::Closed;
            }
            // Destroy waits for a running callback: must not hold the mutex it takes
            if (p != nullptr) (*p)->Destroy(p);
            return Result::OK;
        }

        StreamState getState() override { return state; }

    private:
        SLObjectItf player = nullptr;
        SLPlayItf play = nullptr;
        SLAndroidSimpleBufferQueueItf queue = nullptr;
        std::vector<int16_t> buffers[kNumBuffers];
        std::vector<float> floatBuffer;
        int next = 0;
        volatile StreamState state = StreamState::Uninitialized;
        std::recursive_mutex mutex;

        static void onBufferDone(SLAndroidSimpleBufferQueueItf, void *context) {
            auto *self = static_cast<OpenSLStream *>(context);
            std::lock_guard<std::recursive_mutex> lock(self->mutex);
            if (self->state == StreamState::Started && self->queue != nullptr) {
                self->fillAndEnqueue();
            }
        }

        void fillAndEnqueue() {
            std::vector<int16_t> &buf = buffers[next];
            next = (next + 1) % kNumBuffers;
            int32_t frames = config.framesPerCallback;
            DataCallbackResult r;
            if (config.format == AudioFormat::Float) {
                r = config.callback->onAudioReady(this, floatBuffer.data(), frames);
                for (size_t i = 0; i < buf.size(); i++) buf[i] = toI16(floatBuffer[i]);
            } else {
                r = config.callback->onAudioReady(this, buf.data(), frames);
            }
            if (r == DataCallbackResult::Stop) {
                // like oboe: the stream stops after a Stop result (the last buffer is not played)
                state = StreamState::Stopped;
                return;
            }
            (*queue)->Enqueue(queue, buf.data(), static_cast<SLuint32>(buf.size() * sizeof(int16_t)));
        }
    };

    Result AudioStreamBuilder::openStream(std::shared_ptr<AudioStream> &stream) {
        if (config.callback == nullptr) return Result::ErrorIllegalArgument;
        auto *s = new OpenSLStream(config);
        Result r = s->open();
        if (r != Result::OK) {
            delete s;
            return r;
        }
        stream.reset(s);
        return Result::OK;
    }
} // namespace oboe
