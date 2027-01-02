package app.tuxguitar.player.effects;

/** replaces the drive of a {@link TGEffectChain}. It keeps the last sounds, so each chain needs its own one */
public interface TGEffectAmplifier {

	/** @param samples loud notes are around 1. They are replaced by a sound which is about as loud. At most {@link TGEffectChain#STEP} @param gain 0 to 1 */
	void process(double[] samples, int length, double gain);

	/** forgets the last sounds. Has to be fast, it is called while the song is played */
	void reset();
}
