import { Song, PlaybackStatus, LyricLine } from '../types';

const PLAYLIST: Song[] = [
  {
    id: '1',
    title: 'Midnight City',
    artist: 'M83',
    coverUrl: 'https://picsum.photos/400/400?random=1',
    duration: 243,
    colors: ['#A020F0', '#0000FF', '#FF00FF'] // Purple, Blue, Magenta
  },
  {
    id: '2',
    title: 'Space Oddity',
    artist: 'David Bowie',
    coverUrl: 'https://picsum.photos/400/400?random=2',
    duration: 315,
    colors: ['#FFA500', '#FF4500', '#8B4513'] // Orange, Red-Orange, Brown
  },
  {
    id: '3',
    title: 'Cornfield Chase',
    artist: 'Hans Zimmer',
    coverUrl: 'https://picsum.photos/400/400?random=3',
    duration: 126,
    colors: ['#F0E68C', '#DAA520', '#BDB76B'] // Gold, Khaki
  },
  {
    id: '4',
    title: 'Nightcall',
    artist: 'Kavinsky',
    coverUrl: 'https://picsum.photos/400/400?random=4',
    duration: 256,
    colors: ['#DC143C', '#000000', '#191970'] // Crimson, Black, Midnight Blue
  }
];

type Listener = (state: { song: Song; status: PlaybackStatus; time: number; lyrics: LyricLine[] }) => void;

class MusicService {
  private currentIndex = 0;
  private status: PlaybackStatus = PlaybackStatus.PAUSED;
  private currentTime = 0;
  private currentLyrics: LyricLine[] = [];
  private listeners: Set<Listener> = new Set();
  private intervalId: number | null = null;

  constructor() {
    this.fetchCurrentLyrics();
  }

  subscribe(listener: Listener) {
    this.listeners.add(listener);
    this.emit();
    return () => this.listeners.delete(listener);
  }

  private emit() {
    const song = PLAYLIST[this.currentIndex];
    this.listeners.forEach(l => l({ 
      song, 
      status: this.status, 
      time: this.currentTime,
      lyrics: this.currentLyrics
    }));
  }

  private async fetchCurrentLyrics() {
    const song = PLAYLIST[this.currentIndex];
    this.currentLyrics = []; // Reset lyrics
    this.emit();

    try {
      const url = `https://lrclib.net/api/get?artist_name=${encodeURIComponent(song.artist)}&track_name=${encodeURIComponent(song.title)}`;
      const response = await fetch(url);
      if (response.ok) {
        const data = await response.json();
        if (data.syncedLyrics) {
          this.currentLyrics = this.parseLrc(data.syncedLyrics);
        }
      }
    } catch (error) {
      console.warn('Failed to fetch lyrics:', error);
    }
    this.emit();
  }

  private parseLrc(lrc: string): LyricLine[] {
    const lines = lrc.split('\n');
    const result: LyricLine[] = [];
    // Regex matches [mm:ss.xx] or [mm:ss.xxx]
    const timeRegex = /\[(\d{2}):(\d{2}\.\d{2,3})\]/;

    for (const line of lines) {
      const match = timeRegex.exec(line);
      if (match) {
        const minutes = parseInt(match[1], 10);
        const seconds = parseFloat(match[2]);
        const text = line.replace(timeRegex, '').trim();
        if (text) {
          result.push({ time: minutes * 60 + seconds, text });
        }
      }
    }
    return result;
  }

  play() {
    if (this.status === PlaybackStatus.PLAYING) return;
    this.status = PlaybackStatus.PLAYING;
    this.startTimer();
    this.emit();
  }

  pause() {
    if (this.status === PlaybackStatus.PAUSED) return;
    this.status = PlaybackStatus.PAUSED;
    this.stopTimer();
    this.emit();
  }

  next() {
    this.currentIndex = (this.currentIndex + 1) % PLAYLIST.length;
    this.currentTime = 0;
    this.fetchCurrentLyrics();
    this.emit();
  }

  prev() {
    this.currentIndex = (this.currentIndex - 1 + PLAYLIST.length) % PLAYLIST.length;
    this.currentTime = 0;
    this.fetchCurrentLyrics();
    this.emit();
  }

  private startTimer() {
    if (this.intervalId) return;
    this.intervalId = window.setInterval(() => {
      this.currentTime += 1; // Simplified 1s tick
      const currentSong = PLAYLIST[this.currentIndex];
      if (this.currentTime >= currentSong.duration) {
        this.next();
      } else {
        this.emit();
      }
    }, 1000);
  }

  private stopTimer() {
    if (this.intervalId) {
      clearInterval(this.intervalId);
      this.intervalId = null;
    }
  }

  getCurrentState() {
    return {
      song: PLAYLIST[this.currentIndex],
      status: this.status,
      time: this.currentTime,
      lyrics: this.currentLyrics
    };
  }
}

export const musicService = new MusicService();