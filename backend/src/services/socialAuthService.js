import { applicationDefault, initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import env, { DEFAULT_JWT_SECRET } from '../config/env.js';
import { createSocialUser, findSocialUser } from '../repositories/socialIdentityRepository.js';
import { AppError } from '../utils/AppError.js';
import { socialEmailSchema } from '../validators/authValidator.js';
import { signAccessToken } from './authService.js';

const googleProvider = 'google.com';
const facebookProvider = 'facebook.com';
const invalidTokenErrors = new Set([
  'auth/argument-error',
  'auth/invalid-id-token',
  'auth/id-token-expired',
  'auth/id-token-revoked',
  'auth/user-disabled',
  'auth/user-not-found',
]);
let firebaseApp;

function socialUnavailable() {
  return new AppError('Hiện chưa thể đăng nhập bằng tài khoản liên kết.', 503, 'SOCIAL_AUTH_UNAVAILABLE');
}

function invalidSocialToken() {
  return new AppError('Không thể xác minh tài khoản liên kết.', 401, 'INVALID_SOCIAL_TOKEN');
}

async function verifySocialIdentity(idToken) {
  const projectId = env.FIREBASE_PROJECT_ID;
  if (!projectId || process.env.FIREBASE_AUTH_EMULATOR_HOST ||
      env.JWT.SECRET === DEFAULT_JWT_SECRET || Buffer.byteLength(env.JWT.SECRET) < 32) {
    throw socialUnavailable();
  }

  let auth;
  let decoded;
  try {
    firebaseApp ??= initializeApp({ projectId, credential: applicationDefault() }, 'queuelens-social');
    auth = getAuth(firebaseApp);
    decoded = await auth.verifyIdToken(idToken, true);
  } catch (error) {
    if (invalidTokenErrors.has(error.code)) throw invalidSocialToken();
    console.error('[Social auth] Firebase Admin verification unavailable');
    throw socialUnavailable();
  }

  const provider = decoded.firebase?.sign_in_provider;
  if (provider !== googleProvider && provider !== facebookProvider) {
    throw invalidSocialToken();
  }

  const ids = decoded.firebase?.identities?.[provider];
  const subject = Array.isArray(ids) && ids.length === 1 ? ids[0] : null;
  if (typeof subject !== 'string' || !subject || Buffer.byteLength(subject) > 255) {
    throw invalidSocialToken();
  }
  if (provider === googleProvider && decoded.email_verified !== true) {
    throw invalidSocialToken();
  }

  return { auth, decoded, provider, subject: Buffer.from(subject) };
}

async function getSocialProfile({ auth, decoded, provider, subject }) {
  let profile = decoded;
  if (provider === facebookProvider) {
    // Use the email supplied by Facebook, which may differ from the Firebase account's email.
    let firebaseUser;
    try {
      firebaseUser = await auth.getUser(decoded.uid);
    } catch (error) {
      if (invalidTokenErrors.has(error.code)) throw invalidSocialToken();
      throw socialUnavailable();
    }
    if (firebaseUser.disabled) throw invalidSocialToken();
    profile = firebaseUser.providerData.find((entry) =>
      entry.providerId === provider && entry.uid === subject.toString()
    );
    if (!profile) throw invalidSocialToken();
  }

  const email = socialEmailSchema.validate(profile.email);
  if (email.error) {
    if (provider === googleProvider) throw invalidSocialToken();
    throw new AppError(
      'Facebook không cung cấp địa chỉ email hợp lệ cho QueueLens.',
      422,
      'SOCIAL_EMAIL_REQUIRED'
    );
  }
  const name = provider === googleProvider ? decoded.name : profile.displayName;
  return {
    email: email.value,
    fullName: [...(typeof name === 'string' ? name.trim() : '')].slice(0, 100).join('')
      || (provider === googleProvider ? 'Tài khoản Google' : 'Tài khoản Facebook'),
  };
}

export async function exchangeSocialIdToken(idToken) {
  const identity = await verifySocialIdentity(idToken);
  const { provider, subject } = identity;
  // Google exchanges have always required a verified, valid email, including return visits.
  let profile = provider === googleProvider ? await getSocialProfile(identity) : null;
  let user = await findSocialUser(provider, subject);
  if (!user) {
    profile ??= await getSocialProfile(identity);
    try {
      user = await createSocialUser({ provider, subject, ...profile });
    } catch (error) {
      if (error.code !== 'ER_DUP_ENTRY') throw error;

      // A concurrent exchange may have created this identity. An email collision alone proves no link.
      user = await findSocialUser(provider, subject);
      if (!user) {
        throw new AppError(
          'Email này đã thuộc một tài khoản QueueLens khác. Hãy dùng cách đăng nhập ban đầu.',
          409,
          'SOCIAL_EMAIL_CONFLICT'
        );
      }
    }
  }
  return { token: signAccessToken(user), user };
}
