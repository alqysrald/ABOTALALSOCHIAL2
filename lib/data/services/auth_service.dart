import 'package:dio/dio.dart';
import '../providers/api_client.dart';
import '../models/auth_response.dart';

class AuthService {
  final Dio _dio = ApiClient().dio;

  Future<AuthResponse> login(String login, String password) async {
    try {
      final response = await _dio.post(
        '/login',
        data: {'login': login, 'password': password},
      );
      return AuthResponse.fromJson(response.data);
    } catch (e) {
      rethrow;
    }
  }

  Future<AuthResponse> register(String name, String username, String email, String password, String passwordConfirmation) async {
    try {
      final response = await _dio.post(
        '/register',
        data: {
          'name': name,
          'username': username,
          'email': email,
          'password': password,
          'password_confirmation': passwordConfirmation,
        },
      );
      return AuthResponse.fromJson(response.data);
    } catch (e) {
      rethrow;
    }
  }

  Future<void> logout() async {
    try {
      await _dio.post('/logout');
    } catch (e) {
      rethrow;
    }
  }

  Future<void> forgotPassword(String email) async {
    try {
      await _dio.post('/forgot-password', data: {'email': email});
    } catch (e) {
      rethrow;
    }
  }
  Future<void> resendVerification(String email) async {
    try {
      await _dio.post('/resend-verification', data: {'email': email});
    } catch (e) {
      rethrow;
    }
  }

  Future<void> resetPassword(String email, String password) async {
    try {
      await _dio.post(
        '/reset-password',
        data: {
          'email': email,
          'password': password,
          'password_confirmation': password,
        },
      );
    } catch (e) {
      rethrow;
    }
  }
}
