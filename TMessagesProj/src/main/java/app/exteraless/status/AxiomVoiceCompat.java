package app.exteraless.status;

/** Bounded Telegram 5-bit voice-envelope packing; no codec/JNI access on the UI thread. */
public final class AxiomVoiceCompat {
    private AxiomVoiceCompat() {}
    public static boolean useModernRecorder(int sdk, boolean requested) { return sdk >= 30 && requested; }
    public static byte[] waveform(short[] pcm) {
        if (pcm == null || pcm.length == 0) return null;
        int[] peaks = new int[100];
        for (int i = 0; i < pcm.length; i++) {
            int bar = (int) ((long) i * 100 / pcm.length);
            peaks[bar] = Math.max(peaks[bar], Math.abs((int) pcm[i]));
        }
        long sum = 0;
        for (int peak : peaks) sum += peak;
        int limit = Math.max(2500, (int) (sum * 18 / 1000));
        byte[] packed = new byte[63];
        for (int bar = 0; bar < peaks.length; bar++) {
            int value = Math.min(31, peaks[bar] * 31 / limit);
            int bit = bar * 5;
            packed[bit / 8] |= (byte) (value << (bit % 8));
            if (bit % 8 > 3) packed[bit / 8 + 1] |= (byte) (value >>> (8 - bit % 8));
        }
        return packed;
    }
}
