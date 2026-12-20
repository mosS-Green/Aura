export interface LyricLine {
  time: number; // in seconds
  text: string;
}

export interface Song {
  id: string;
  title: string;
  artist: string;
  coverUrl: string; // Placeholder or color source
  duration: number; // in seconds
  colors: [string, string, string]; // Hex codes for the aura
}

export enum PlaybackStatus {
  PLAYING,
  PAUSED,
  STOPPED
}

export interface PlayerState {
  currentSong: Song | null;
  status: PlaybackStatus;
  currentTime: number; // in seconds
  lyrics: LyricLine[];
}