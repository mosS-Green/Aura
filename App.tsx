import React, { useState } from 'react';
import { SetupScreen } from './components/SetupScreen';
import { PlayerScreen } from './components/PlayerScreen';

const App: React.FC = () => {
  const [setupComplete, setSetupComplete] = useState(false);

  return (
    <main className="w-full h-screen bg-black text-white antialiased">
      {!setupComplete ? (
        <SetupScreen onComplete={() => setSetupComplete(true)} />
      ) : (
        <PlayerScreen />
      )}
    </main>
  );
};

export default App;