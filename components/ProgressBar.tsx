import React from 'react';

interface ProgressBarProps {
  current: number;
  total: number;
}

export const ProgressBar: React.FC<ProgressBarProps> = ({ current, total }) => {
  const percentage = Math.min(Math.max((current / total) * 100, 0), 100);

  const formatTime = (seconds: number) => {
    const mins = Math.floor(seconds / 60);
    const secs = Math.floor(seconds % 60);
    return `${mins}:${secs.toString().padStart(2, '0')}`;
  };

  return (
    <div className="w-full max-w-xs mx-auto mt-6">
      <div className="flex justify-between text-[10px] text-white/40 mb-2 font-thin tracking-wider">
        <span>{formatTime(current)}</span>
        <span>{formatTime(total)}</span>
      </div>
      <div className="h-[2px] w-full bg-white/10 rounded-full overflow-hidden">
        <div 
          className="h-full bg-white/80 rounded-full transition-all duration-1000 ease-linear"
          style={{ width: `${percentage}%` }}
        />
      </div>
    </div>
  );
};