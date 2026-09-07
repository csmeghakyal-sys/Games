import { useEffect, useRef, useState, useCallback } from 'react';
import { Camera, ScanFace, CheckCircle, XCircle, Loader2 } from 'lucide-react';
import { api } from '../api';
import { loadFaceModels, detectFace, findBestMatch } from '../utils/faceRecognition';
import { FaceDescriptor } from '../types';

type ScanState = 'idle' | 'loading' | 'scanning' | 'success' | 'error';

export default function FaceCheckInPage() {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const scanIntervalRef = useRef<number | null>(null);

  const [state, setState] = useState<ScanState>('idle');
  const [message, setMessage] = useState('');
  const [matchedUser, setMatchedUser] = useState<{ name: string; employee_id: string | null } | null>(null);
  const [descriptors, setDescriptors] = useState<FaceDescriptor[]>([]);
  const [cameraActive, setCameraActive] = useState(false);

  useEffect(() => {
    loadFaceModels()
      .then(() => api.users.faceDescriptors())
      .then(setDescriptors)
      .catch(err => {
        setState('error');
        setMessage('Failed to load face recognition models');
        console.error(err);
      });

    return () => stopCamera();
  }, []);

  const startCamera = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'user', width: 640, height: 480 },
      });
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      streamRef.current = stream;
      setCameraActive(true);
      setState('scanning');
      setMessage('Position your face in the camera frame');
    } catch {
      setState('error');
      setMessage('Camera access denied. Please allow camera permissions.');
    }
  };

  const stopCamera = () => {
    if (scanIntervalRef.current) {
      clearInterval(scanIntervalRef.current);
      scanIntervalRef.current = null;
    }
    if (streamRef.current) {
      streamRef.current.getTracks().forEach(t => t.stop());
      streamRef.current = null;
    }
    setCameraActive(false);
  };

  const performScan = useCallback(async () => {
    if (!videoRef.current || descriptors.length === 0) return;

    const descriptor = await detectFace(videoRef.current);
    if (!descriptor) return;

    const match = findBestMatch(descriptor, descriptors);
    if (!match) {
      setMessage('Face not recognized. Please register your face in Profile.');
      return;
    }

    if (scanIntervalRef.current) {
      clearInterval(scanIntervalRef.current);
      scanIntervalRef.current = null;
    }

    setState('loading');
    setMessage(`Recognized: ${match.name}. Checking in...`);

    try {
      await api.attendance.faceCheckIn(match.id);
      setMatchedUser({ name: match.name, employee_id: match.employee_id });
      setState('success');
      setMessage(`Welcome, ${match.name}! Check-in successful.`);
      stopCamera();
    } catch (err) {
      setState('error');
      setMessage(err instanceof Error ? err.message : 'Check-in failed');
      setTimeout(() => {
        setState('scanning');
        scanIntervalRef.current = window.setInterval(performScan, 1500);
      }, 3000);
    }
  }, [descriptors]);

  useEffect(() => {
    if (state === 'scanning' && cameraActive) {
      scanIntervalRef.current = window.setInterval(performScan, 1500);
      return () => {
        if (scanIntervalRef.current) clearInterval(scanIntervalRef.current);
      };
    }
  }, [state, cameraActive, performScan]);

  const handleReset = () => {
    setState('idle');
    setMessage('');
    setMatchedUser(null);
    stopCamera();
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-gray-900">Face Check-In</h1>
        <p className="text-gray-500">Use facial recognition to mark your attendance</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="card">
          <div className="relative aspect-[4/3] bg-gray-900 rounded-xl overflow-hidden mb-4">
            <video
              ref={videoRef}
              className="w-full h-full object-cover"
              playsInline
              muted
            />
            <canvas ref={canvasRef} className="hidden" />

            {state === 'scanning' && (
              <div className="absolute inset-0 flex items-center justify-center">
                <div className="w-48 h-48 border-2 border-primary-400 rounded-full animate-pulse opacity-50" />
              </div>
            )}

            {state === 'success' && (
              <div className="absolute inset-0 bg-green-500/20 flex items-center justify-center">
                <CheckCircle className="w-20 h-20 text-green-500" />
              </div>
            )}

            {state === 'error' && (
              <div className="absolute inset-0 bg-red-500/20 flex items-center justify-center">
                <XCircle className="w-20 h-20 text-red-500" />
              </div>
            )}

            {!cameraActive && state === 'idle' && (
              <div className="absolute inset-0 flex items-center justify-center">
                <Camera className="w-16 h-16 text-gray-600" />
              </div>
            )}

            {state === 'loading' && (
              <div className="absolute inset-0 bg-black/50 flex items-center justify-center">
                <Loader2 className="w-12 h-12 text-white animate-spin" />
              </div>
            )}
          </div>

          <div className="text-center space-y-3">
            {message && (
              <p className={`text-sm font-medium ${
                state === 'success' ? 'text-green-600' :
                state === 'error' ? 'text-red-600' :
                'text-gray-600'
              }`}>
                {message}
              </p>
            )}

            {state === 'idle' && (
              <button className="btn-primary w-full py-3" onClick={startCamera}>
                <ScanFace className="w-5 h-5" /> Start Face Scan
              </button>
            )}

            {(state === 'success' || state === 'error') && (
              <button className="btn-secondary w-full" onClick={handleReset}>
                Scan Again
              </button>
            )}

            {state === 'scanning' && (
              <button className="btn-secondary w-full" onClick={handleReset}>
                Cancel
              </button>
            )}
          </div>
        </div>

        <div className="space-y-4">
          <div className="card">
            <h2 className="text-lg font-semibold mb-3">How it works</h2>
            <ol className="space-y-3 text-sm text-gray-600">
              <li className="flex gap-3">
                <span className="w-6 h-6 rounded-full bg-primary-100 text-primary-700 flex items-center justify-center text-xs font-bold shrink-0">1</span>
                Register your face in the Profile page (one-time setup)
              </li>
              <li className="flex gap-3">
                <span className="w-6 h-6 rounded-full bg-primary-100 text-primary-700 flex items-center justify-center text-xs font-bold shrink-0">2</span>
                Click "Start Face Scan" and allow camera access
              </li>
              <li className="flex gap-3">
                <span className="w-6 h-6 rounded-full bg-primary-100 text-primary-700 flex items-center justify-center text-xs font-bold shrink-0">3</span>
                Position your face within the circle and wait for recognition
              </li>
              <li className="flex gap-3">
                <span className="w-6 h-6 rounded-full bg-primary-100 text-primary-700 flex items-center justify-center text-xs font-bold shrink-0">4</span>
                Attendance is automatically recorded upon successful match
              </li>
            </ol>
          </div>

          <div className="card">
            <h2 className="text-lg font-semibold mb-3">Registered Faces</h2>
            <p className="text-2xl font-bold text-primary-600">{descriptors.length}</p>
            <p className="text-sm text-gray-500">employees with face data registered</p>
          </div>

          {matchedUser && state === 'success' && (
            <div className="card bg-green-50 border-green-200">
              <h3 className="font-semibold text-green-800">Check-in Confirmed</h3>
              <p className="text-green-700 mt-1">{matchedUser.name}</p>
              {matchedUser.employee_id && (
                <p className="text-sm text-green-600">ID: {matchedUser.employee_id}</p>
              )}
              <p className="text-sm text-green-600 mt-2">{new Date().toLocaleTimeString()}</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
