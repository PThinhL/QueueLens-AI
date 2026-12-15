import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import env from '../config/env.js';
import { AppError } from '../utils/AppError.js';
import {
  createUser,
  findUserByEmail,
  findUserById,
  getUserStats,
} from '../repositories/userRepository.js';

export function signAccessToken(user) {
  return jwt.sign(
    {
      id: user.id,
      email: user.email,
    },
    env.JWT.SECRET,
    { expiresIn: env.JWT.EXPIRES_IN }
  );
}

export function hashPassword(password) {
  return bcrypt.hash(password, 10);
}

export async function registerUser({ fullName, email, password }) {
  const existingUser = await findUserByEmail(email);
  if (existingUser) {
    throw new AppError('Email này đã được đăng ký', 409, 'EMAIL_ALREADY_EXISTS');
  }

  const passwordHash = await hashPassword(password);
  const userId = await createUser({
    email,
    passwordHash,
    fullName,
  });

  const user = await findUserById(userId);
  const token = signAccessToken(user);

  return {
    token,
    user,
  };
}

export async function loginUser({ email, password }) {
  const userRecord = await findUserByEmail(email);
  if (!userRecord?.password_hash) {
    throw new AppError('Email hoặc mật khẩu không chính xác', 401, 'INVALID_CREDENTIALS');
  }

  const isPasswordValid = await bcrypt.compare(password, userRecord.password_hash);
  if (!isPasswordValid) {
    throw new AppError('Email hoặc mật khẩu không chính xác', 401, 'INVALID_CREDENTIALS');
  }

  const user = {
    id: userRecord.id,
    email: userRecord.email,
    full_name: userRecord.full_name,
    created_at: userRecord.created_at,
  };

  const token = signAccessToken(user);

  return {
    token,
    user,
  };
}

export async function getCurrentUserProfile(userId) {
  const user = await findUserById(userId);
  if (!user) {
    throw new AppError('Không tìm thấy tài khoản người dùng', 404, 'USER_NOT_FOUND');
  }

  const stats = await getUserStats(userId);

  return {
    user,
    stats,
  };
}
