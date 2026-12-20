import React from 'react';
import { Play, Pause, SkipBack, SkipForward } from 'lucide-react';
import { PlaybackStatus } from '../types';

interface ControlsProps {
  status: PlaybackStatus;
  onPlayPause: () => void;
  onNext: () => void;
  onPrev: () => void;
}

export const Controls: React.FC<ControlsProps> = ({ status, onPlayPause, onNext, onPrev }) => {
  return (
    <div className="flex items-center justify-center space-x-16 mt-4">
      <button 
        onClick={onPrev}
        className="text-white/40 hover:text-white transition-colors duration-300 p-2 focus:outline-none focus:text-white"
        aria-label="Previous"
      >
        <SkipBack size={24} strokeWidth={1} />
      </button>

      <button 
        onClick={onPlayPause}
        className="text-white hover:text-white/80 transition-transform duration-300 active:scale-95 p-2 focus:outline-none"
        aria-label={status === PlaybackStatus.PLAYING ? "Pause" : "Play"}
      >
        {status === PlaybackStatus.PLAYING ? (
          <Pause size={36} strokeWidth={1} />
        ) : (
          <Play size={36} strokeWidth={1} className="ml-1" />
        )}
      </button>

      <button 
        onClick={onNext}
        className="text-white/40 hover:text-white transition-colors duration-300 p-2 focus:outline-none focus:text-white"
        aria-label="Next"
      >
        <SkipForward size={24} strokeWidth={1} />
      </button>
    </div>
  );
};