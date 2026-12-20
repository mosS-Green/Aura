import React, { useState } from 'react';
import { requestWakeLock } from '../services/wakeLockService';
import { Check, Music, Shield } from 'lucide-react';

interface SetupScreenProps {
  onComplete: () => void;
}

export const SetupScreen: React.FC<SetupScreenProps> = ({ onComplete }) => {
  const [step, setStep] = useState(0);

  const handleStart = async () => {
    // 1. Request Wake Lock (needs gesture)
    await requestWakeLock();
    // 2. Request Fullscreen (optional, improves AOD feel)
    if (document.documentElement.requestFullscreen) {
        try {
            await document.documentElement.requestFullscreen();
        } catch (e) {
            console.log("Fullscreen denied or not supported");
        }
    }
    
    setStep(1);
    
    // Artificial delay to show success
    setTimeout(() => {
        onComplete();
    }, 800);
  };

  return (
    <div className="w-full h-screen bg-black flex flex-col items-center justify-center text-white relative overflow-hidden">
        {/* Decorative faint glow */}
        <div className="absolute top-1/2 left-1/2 -translate-x-1/2 -translate-y-1/2 w-64 h-64 bg-white/5 rounded-full blur-[80px]" />
        
        <div className="relative z-10 max-w-sm text-center px-6">
            <div className="mb-8 flex justify-center">
                <div className="w-16 h-16 rounded-2xl border border-white/10 flex items-center justify-center bg-white/5 backdrop-blur-md">
                    <Music size={32} strokeWidth={1} className="text-white/80" />
                </div>
            </div>

            <h1 className="text-2xl font-light mb-4 tracking-wide">Aura AOD</h1>
            
            <p className="text-sm text-white/50 leading-relaxed mb-12 font-light">
                This app requires permission to keep your screen awake to function as an Always-On Display music visualizer.
            </p>

            <div className="space-y-4">
                <div className="flex items-center space-x-4 p-4 border border-white/10 rounded-lg bg-white/5">
                    <Shield size={20} className="text-white/60" strokeWidth={1} />
                    <div className="text-left flex-1">
                        <h3 className="text-sm font-normal text-white/90">Wake Lock</h3>
                        <p className="text-[10px] text-white/40">Required to prevent sleep during playback</p>
                    </div>
                    {step === 1 && <Check size={16} className="text-green-400" />}
                </div>
            </div>

            <button 
                onClick={handleStart}
                className="mt-12 w-full py-4 bg-white text-black text-xs font-bold tracking-[0.2em] uppercase rounded-lg hover:bg-gray-200 transition-colors"
            >
                Enable & Start
            </button>
        </div>
    </div>
  );
};