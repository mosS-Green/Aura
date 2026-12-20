export const requestWakeLock = async (): Promise<WakeLockSentinel | null> => {
  if ('wakeLock' in navigator) {
    try {
      const lock = await navigator.wakeLock.request('screen');
      console.log('Wake Lock active');
      return lock;
    } catch (err) {
      console.error('Wake Lock request failed:', err);
      return null;
    }
  }
  return null;
};