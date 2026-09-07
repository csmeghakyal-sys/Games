import { useEffect, useRef, useState } from 'react';
import { ScanFace, Camera, CheckCircle, Loader2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { api } from '../api';
import { loadFaceModels, detectFace } from '../utils/faceRecognition';

export default function ProfilePage() {
  const { user, refreshUser } = useAuth();
  const videoRef = useRef<HTMLVideoElement>(null);
  const streamRef = useRef<MediaStream | null>(null);

  const [cameraActive, setCameraActive] = useState(false);
  const [registering, setRegistering] = useState(false);
  const [message, setMessage] = useState('');
  const [modelsReady, setModelsReady] = useState(false);

  useEffect(() => {
    loadFaceModels()
      .then(() => setModelsReady(true))
      .catch(() => setMessage('Failed to load face recognition models'));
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
    } catch {
      setMessage('Camera access denied');
    }
  };

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach(t => t.stop());
      streamRef.current = null;
    }
    setCameraActive(false);
  };

  const registerFace = async () => {
    if (!videoRef.current) return;
    setRegistering(true);
    setMessage('');

    try {
      const descriptor = await detectFace(videoRef.current);
      if (!descriptor) {
        setMessage('No face detected. Please position your face clearly in the camera.');
        setRegistering(false);
        return;
      }

      await api.auth.registerFace(Array.from(descriptor));
      await refreshUser();
      setMessage('Face registered successfully!');
      stopCamera();
    } catch (err) {
      setMessage(err instanceof Error ? err.message : 'Registration failed');
    } finally {
      setRegistering(false);
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold text-gray-900">Profile</h1>
        <p className="text-gray-500">Manage your account and face registration</p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="card">
          <h2 className="text-lg font-semibold mb-4">Account Information</h2>
          <div className="space-y-4">
            <div className="flex items-center gap-4">
              <div className="w-16 h-16 rounded-full bg-primary-100 flex items-center justify-center">
                <span className="text-primary-700 font-bold text-xl">
                  {user?.name?.split(' ').map(n => n[0]).join('').slice(0, 2)}
                </span>
              </div>
              <div>
                <h3 className="font-semibold text-lg">{user?.name}</h3>
                <p className="text-sm text-gray-500">{user?.role === 'admin' ? 'Administrator' : 'Employee'}</p>
              </div>
            </div>
            <div className="grid grid-cols-2 gap-4 pt-4 border-t border-gray-100">
              <div>
                <p className="text-xs text-gray-500 uppercase font-medium">Email</p>
                <p className="text-sm mt-1">{user?.email}</p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase font-medium">Employee ID</p>
                <p className="text-sm mt-1">{user?.employee_id || '—'}</p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase font-medium">Department</p>
                <p className="text-sm mt-1">{user?.department || '—'}</p>
              </div>
              <div>
                <p className="text-xs text-gray-500 uppercase font-medium">Phone</p>
                <p className="text-sm mt-1">{user?.phone || '—'}</p>
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-lg font-semibold">Face Registration</h2>
            {user?.has_face_registered && (
              <span className="flex items-center gap-1 text-green-600 text-sm font-medium">
                <CheckCircle className="w-4 h-4" /> Registered
              </span>
            )}
          </div>

          {!modelsReady ? (
            <div className="flex items-center justify-center py-12">
              <Loader2 className="w-8 h-8 animate-spin text-primary-600" />
            </div>
          ) : (
            <>
              <div className="relative aspect-[4/3] bg-gray-900 rounded-xl overflow-hidden mb-4">
                <video ref={videoRef} className="w-full h-full object-cover" playsInline muted />
                {!cameraActive && (
                  <div className="absolute inset-0 flex items-center justify-center">
                    <Camera className="w-12 h-12 text-gray-600" />
                  </div>
                )}
              </div>

              {message && (
                <p className={`text-sm mb-3 ${message.includes('success') ? 'text-green-600' : 'text-red-600'}`}>
                  {message}
                </p>
              )}

              <div className="flex gap-3">
                {!cameraActive ? (
                  <button className="btn-primary flex-1" onClick={startCamera}>
                    <Camera className="w-4 h-4" /> Open Camera
                  </button>
                ) : (
                  <>
                    <button className="btn-secondary flex-1" onClick={stopCamera}>Cancel</button>
                    <button className="btn-primary flex-1" onClick={registerFace} disabled={registering}>
                      {registering ? (
                        <><Loader2 className="w-4 h-4 animate-spin" /> Registering...</>
                      ) : (
                        <><ScanFace className="w-4 h-4" /> {user?.has_face_registered ? 'Update Face' : 'Register Face'}</>
                      )}
                    </button>
                  </>
                )}
              </div>

              <p className="text-xs text-gray-500 mt-3">
                Face data is stored as a mathematical descriptor and cannot be used to reconstruct your image.
              </p>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
