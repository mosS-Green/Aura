import React from 'react';

interface AmbientAuraProps {
  colors: [string, string, string];
  dimmed: boolean;
}

export const AmbientAura: React.FC<AmbientAuraProps> = ({ colors, dimmed }) => {
  // Convert hex to rgba for softer edges
  const styleBlob1 = { backgroundColor: colors[0], opacity: dimmed ? 0.3 : 0.7 };
  const styleBlob2 = { backgroundColor: colors[1], opacity: dimmed ? 0.3 : 0.6 };
  const styleBlob3 = { backgroundColor: colors[2], opacity: dimmed ? 0.3 : 0.5 };

  return (
    <div className={`absolute inset-0 flex items-center justify-center pointer-events-none transition-opacity duration-[2000ms] ${dimmed ? 'opacity-30' : 'opacity-100'}`}>
      
      {/* The Aura Container - Made smaller for a tighter center glow */}
      <div className="relative w-[200px] h-[200px] md:w-[300px] md:h-[300px]">
        
        {/* Blobs Layer - heavily blurred */}
        <div className="absolute inset-0 filter blur-[60px] md:blur-[100px] mix-blend-screen">
          <div 
            className="absolute top-0 left-0 w-2/3 h-2/3 rounded-full animate-float-1 transition-colors duration-[3000ms]"
            style={styleBlob1} 
          />
          <div 
            className="absolute bottom-0 right-0 w-2/3 h-2/3 rounded-full animate-float-2 transition-colors duration-[3000ms]" 
            style={styleBlob2} 
          />
          <div 
            className="absolute top-1/2 left-1/2 transform -translate-x-1/2 -translate-y-1/2 w-1/2 h-1/2 rounded-full animate-float-3 transition-colors duration-[3000ms]" 
            style={styleBlob3} 
          />
        </div>

        {/* Texture/Grain Layer - Increased opacity for more visible grain */}
        <div className="absolute inset-0 bg-noise opacity-60 mix-blend-overlay"></div>
      </div>

      {/* Global Vignette - Ensures pure black edges */}
      <div 
        className="absolute inset-0"
        style={{
          background: 'radial-gradient(circle, transparent 15%, #000000 65%, #000000 100%)'
        }}
      ></div>
      
    </div>
  );
};