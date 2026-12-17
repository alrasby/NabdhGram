// This processor runs on the audio thread, so packet timing follows the microphone.
class ReviewPcm extends AudioWorkletProcessor {
  constructor() {
    super();
    this.samples = new Int16Array(320);
    this.length = 0;
  }

  process(inputs) {
    const channel = inputs[0][0];
    if (!channel) return true;
    for (const sample of channel) {
      this.samples[this.length++] = Math.max(-32768, Math.min(32767, sample * 32768));
      if (this.length === this.samples.length) {
        const frame = this.samples.buffer;
        this.port.postMessage(frame, [frame]);
        this.samples = new Int16Array(320);
        this.length = 0;
      }
    }
    return true;
  }
}

registerProcessor('review-pcm', ReviewPcm);
