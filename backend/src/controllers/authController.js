import {
  getCurrentUserProfile,
  loginUser,
  registerUser,
} from '../services/authService.js';
import { sendCreated, sendSuccess } from '../utils/responseHelper.js';
import { requireRecoveryConfig, issueResetCode, replacePassword } from '../services/passwordResetService.js';
import { exchangeSocialIdToken } from '../services/socialAuthService.js';

export async function socialExchange(req, res, next) {
  try {
    const result = await exchangeSocialIdToken(req.body.id_token);
    return sendSuccess(res, result, 'Đăng nhập thành công');
  } catch (error) {
    return next(error);
  }
}

export function forgotPassword(req, res, next) {
  try {
    requireRecoveryConfig();
  } catch (error) {
    return next(error);
  }

  // Acknowledge before accessing the account or SMTP so their timing cannot identify an account.
  res.once('finish', () => {
    void issueResetCode(req.body.email).catch(() => {
      console.error('[Password recovery] Unable to issue or deliver a reset code');
    });
  });
  res.set('Cache-Control', 'no-store');
  return sendSuccess(
    res, null, 'Nếu email khớp với tài khoản và đủ điều kiện gửi, bạn sẽ nhận được mã xác minh.', 202
  );
}

export async function resetPassword(req, res, next) {
  try {
    await replacePassword(req.body);
    res.set('Cache-Control', 'no-store');
    return sendSuccess(res, null, 'Đổi mật khẩu thành công. Vui lòng đăng nhập lại.');
  } catch (error) {
    return next(error);
  }
}

export async function register(req, res, next) {
  try {
    const { full_name: fullName, email, password } = req.body;
    const result = await registerUser({ fullName, email, password });

    return sendCreated(res, result, 'Đăng ký tài khoản thành công');
  } catch (error) {
    return next(error);
  }
}

export async function login(req, res, next) {
  try {
    const { email, password } = req.body;
    const result = await loginUser({ email, password });

    return sendSuccess(res, result, 'Đăng nhập thành công');
  } catch (error) {
    return next(error);
  }
}

export async function getMe(req, res, next) {
  try {
    const result = await getCurrentUserProfile(req.user.id);

    return sendSuccess(res, result, 'Lấy thông tin tài khoản thành công');
  } catch (error) {
    return next(error);
  }
}
