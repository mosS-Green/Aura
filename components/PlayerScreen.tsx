import React, { useEffect, useState, useRef, useCallback } from 'react';
import { musicService } from '../services/musicService';
import { PlaybackStatus, Song, LyricLine } from '../types';
import { AmbientAura } from './AmbientAura';
import { Controls } from './Controls';
import { ProgressBar } from './ProgressBar';

// Constants for activity simulation
const DIM_TIMEOUT_MS = 7000;
const OFF_TIMEOUT_MS = 10000;

export const PlayerScreen: React.FC = () => {
  const [song, setSong] = useState<Song | null>(null);
  const [status, setStatus] = useState<PlaybackStatus>(PlaybackStatus.PAUSED);
  const [currentTime, setCurrentTime] = useState(0);
  const [lyrics, setLyrics] = useState<LyricLine[]>([]);
  
  // AOD State
  const [lastActiveTime, setLastActiveTime] = useState<number>(Date.now());
  const [isDimmed, setIsDimmed] = useState(false);
  const [isScreenOff, setIsScreenOff] = useState(false);

  // Refs needed for intervals
  const statusRef = useRef(status);
  statusRef.current = status;

  // 1. Subscribe to Music Service
  useEffect(() => {
    const unsubscribe = musicService.subscribe((state) => {
      setSong(state.song);
      setStatus(state.status);
      setCurrentTime(state.time);
      setLyrics(state.lyrics);

      if (state.status === PlaybackStatus.PLAYING) {
         resetActivityTimer(); 
      }
    });

    const initial = musicService.getCurrentState();
    setSong(initial.song);
    setStatus(initial.status);
    setCurrentTime(initial.time);
    setLyrics(initial.lyrics);

    return () => unsubscribe();
  }, []);

  // 2. Activity Monitoring
  const resetActivityTimer = useCallback(() => {
    setLastActiveTime(Date.now());
    setIsDimmed(false);
    setIsScreenOff(false);
  }, []);

  useEffect(() => {
    window.addEventListener('mousemove', resetActivityTimer);
    window.addEventListener('touchstart', resetActivityTimer);
    window.addEventListener('click', resetActivityTimer);
    return () => {
      window.removeEventListener('mousemove', resetActivityTimer);
      window.removeEventListener('touchstart', resetActivityTimer);
      window.removeEventListener('click', resetActivityTimer);
    };
  }, [resetActivityTimer]);

  // 3. AOD Logic
  useEffect(() => {
    const interval = setInterval(() => {
      const now = Date.now();
      const timeSinceActive = now - lastActiveTime;

      if (timeSinceActive > DIM_TIMEOUT_MS) {
        if (!isDimmed) setIsDimmed(true);
      }

      if (statusRef.current !== PlaybackStatus.PLAYING && timeSinceActive > OFF_TIMEOUT_MS) {
        if (!isScreenOff) setIsScreenOff(true);
      }
    }, 1000);

    return () => clearInterval(interval);
  }, [lastActiveTime, isDimmed, isScreenOff]);

  // Handlers
  const handlePlayPause = () => {
    if (status === PlaybackStatus.PLAYING) {
      musicService.pause();
    } else {
      musicService.play();
    }
    resetActivityTimer();
  };

  const handleNext = () => {
    musicService.next();
    resetActivityTimer();
  };

  const handlePrev = () => {
    musicService.prev();
    resetActivityTimer();
  };

  // Find active lyric
  const activeLyricIndex = lyrics.findIndex((line, i) => {
    const nextLineTime = lyrics[i + 1]?.time || Infinity;
    return currentTime >= line.time && currentTime < nextLineTime;
  });

  const activeLyric = activeLyricIndex !== -1 ? lyrics[activeLyricIndex] : null;

  if (!song) return null;

  if (isScreenOff) {
    return (
      <div 
        onClick={resetActivityTimer}
        className="fixed inset-0 bg-black z-50 cursor-pointer flex items-center justify-center"
      >
        <div className="text-white/10 text-xs font-thin tracking-[0.2em] animate-pulse">
          TOUCH TO WAKE
        </div>
      </div>
    );
  }

  return (
    <div className="relative w-full h-screen bg-black overflow-hidden select-none flex flex-col justify-between">
      {/* Background Aura */}
      <AmbientAura colors={song.colors} dimmed={isDimmed} />

      {/* Dimming Overlay */}
      <div 
        className="absolute inset-0 bg-black pointer-events-none transition-opacity duration-[2000ms] ease-in-out z-0"
        style={{ opacity: isDimmed ? 0.7 : 0 }}
      ></div>

      {/* TOP SECTION: Meta Info */}
      <div className={`relative z-10 w-full pt-16 pb-8 flex flex-col items-center transition-opacity duration-1000 ${isDimmed ? 'opacity-30' : 'opacity-100'}`}>
        <h1 className="text-2xl md:text-3xl font-light tracking-tight text-white mb-2 text-center px-6">
          {song.title}
        </h1>
        <p className="text-sm md:text-base font-thin text-white/50 tracking-[0.2em] uppercase">
          {song.artist}
        </p>
      </div>

      {/* MIDDLE SECTION: Lyrics */}
      <div className={`relative z-10 flex-1 flex flex-col items-center justify-center px-8 transition-opacity duration-500 ${isDimmed ? 'opacity-20 blur-[1px]' : 'opacity-100'}`}>
        {lyrics.length > 0 ? (
          <div className="text-center max-w-lg">
             {/* Show previous line faint */}
            {activeLyricIndex > 0 && (
                <p className="text-white/20 text-sm md:text-lg mb-4 font-thin blur-[1px] transition-all duration-700">
                    {lyrics[activeLyricIndex - 1].text}
                </p>
            )}
            
            {/* Active Line */}
            <p className="text-white text-lg md:text-2xl font-light leading-relaxed transition-all duration-300 transform scale-105">
              {activeLyric ? activeLyric.text : "..."}
            </p>

             {/* Show next line faint */}
            {activeLyricIndex < lyrics.length - 1 && (
                 <p className="text-white/20 text-sm md:text-lg mt-4 font-thin blur-[1px] transition-all duration-700">
                    {lyrics[activeLyricIndex + 1].text}
                </p>
            )}
          </div>
        ) : (
          <div className="text-white/10 font-thin tracking-widest text-xs">NO LYRICS AVAILABLE</div>
        )}
      </div>

      {/* BOTTOM SECTION: Controls */}
      <div className={`relative z-10 w-full pb-16 flex flex-col items-center transition-opacity duration-1000 ${isDimmed ? 'opacity-30' : 'opacity-100'}`}>
        <div className="w-64 md:w-80">
          <ProgressBar current={currentTime} total={song.duration} />
        </div>
        
        <Controls 
          status={status}
          onPlayPause={handlePlayPause}
          onNext={handleNext}
          onPrev={handlePrev}
        />
      </div>

    </div>
  );
};