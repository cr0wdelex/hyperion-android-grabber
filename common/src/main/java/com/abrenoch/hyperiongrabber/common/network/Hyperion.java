package com.abrenoch.hyperiongrabber.common.network;

import com.abrenoch.hyperiongrabber.common.HyperionProto.ClearRequest;
import com.abrenoch.hyperiongrabber.common.HyperionProto.ColorRequest;
import com.abrenoch.hyperiongrabber.common.HyperionProto.HyperionReply;
import com.abrenoch.hyperiongrabber.common.HyperionProto.HyperionRequest;
import com.abrenoch.hyperiongrabber.common.HyperionProto.ImageRequest;
import com.google.protobuf.ByteString;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

package com.abrenoch.hyperiongrabber.common.util;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.Log;

import java.nio.ByteBuffer;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Optimized for handling high-resolution screen captures
 */
public class ImageProcessor {
    private static final String TAG = "ImageProcessor";

    /**
     * Downsamples raw RGB image data to a smaller size
     * 
     * @param data Original image data (RGB format)
     * @param width Original width
     * @param height Original height
     * @param newWidth Target width
     * @param newHeight Target height
     * @return Downsampled image data
     */
    public static byte[] downsample(byte[] data, int width, int height, int newWidth, int newHeight) {
        if (width <= 0 || height <= 0 || newWidth <= 0 || newHeight <= 0) {
            Log.e(TAG, "Invalid dimensions for downsampling");
            return data;
        }
        
        if (width == newWidth && height == newHeight) {
            return data;
        }
        
        try {
            // For large resolutions, use a more efficient algorithm
            if (width * height > 1920 * 1080) {
                return efficientDownsample(data, width, height, newWidth, newHeight);
            } else {
                return standardDownsample(data, width, height, newWidth, newHeight);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error downsampling image: " + e.getMessage());
            return data;
        }
    }
    
    /**
     * Standard downsampling method using Bitmap
     * Works well for moderate resolutions
     */
    private static byte[] standardDownsample(byte[] data, int width, int height, int newWidth, int newHeight) {
        // Create a bitmap from the RGB data
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int index = (y * width + x) * 3;
                if (index + 2 < data.length) {
                    int r = data[index] & 0xFF;
                    int g = data[index + 1] & 0xFF;
                    int b = data[index + 2] & 0xFF;
                    pixels[y * width + x] = Color.rgb(r, g, b);
                }
            }
        }
        
        Bitmap originalBitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        
        // Scale the bitmap
        Bitmap scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, newWidth, newHeight, true);
        originalBitmap.recycle();
        
        // Convert back to RGB byte array
        byte[] result = new byte[newWidth * newHeight * 3];
        int[] scaledPixels = new int[newWidth * newHeight];
        scaledBitmap.getPixels(scaledPixels, 0, newWidth, 0, 0, newWidth, newHeight);
        
        for (int y = 0; y < newHeight; y++) {
            for (int x = 0; x < newWidth; x++) {
                int pixel = scaledPixels[y * newWidth + x];
                int index = (y * newWidth + x) * 3;
                result[index] = (byte) Color.red(pixel);
                result[index + 1] = (byte) Color.green(pixel);
                result[index + 2] = (byte) Color.blue(pixel);
            }
        }
        
        scaledBitmap.recycle();
        return result;
    }
    
    /**
     * More efficient downsampling for very large resolutions
     * Uses direct pixel sampling to avoid OOM errors
     */
    private static byte[] efficientDownsample(byte[] data, int width, int height, int newWidth, int newHeight) {
        byte[] result = new byte[newWidth * newHeight * 3];
        
        float xRatio = width / (float) newWidth;
        float yRatio = height / (float) newHeight;
        
        for (int y = 0; y < newHeight; y++) {
            for (int x = 0; x < newWidth; x++) {
                // Find the corresponding pixel in the original image
                int srcX = Math.min((int) (x * xRatio), width - 1);
                int srcY = Math.min((int) (y * yRatio), height - 1);
                
                // Get the RGB values from the original image
                int srcIndex = (srcY * width + srcX) * 3;
                int destIndex = (y * newWidth + x) * 3;
                
                if (srcIndex + 2 < data.length && destIndex + 2 < result.length) {
                    result[destIndex] = data[srcIndex];         // R
                    result[destIndex + 1] = data[srcIndex + 1]; // G
                    result[destIndex + 2] = data[srcIndex + 2]; // B
                }
            }
        }
        
        return result;
    }
    
    /**
     * Compresses an RGB image to reduce its size for network transmission
     * 
     * @param data RGB image data
     * @param width Image width
     * @param height Image height
     * @param quality Compression quality (0-100)
     * @return Compressed image data
     */
    public static byte[] compressImage(byte[] data, int width, int height, int quality) {
        try {
            // Convert RGB to Bitmap
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int index = (y * width + x) * 3;
                    if (index + 2 < data.length) {
                        int r = data[index] & 0xFF;
                        int g = data[index + 1] & 0xFF;
                        int b = data[index + 2] & 0xFF;
                        pixels[y * width + x] = Color.rgb(r, g, b);
                    }
                }
            }
            
            Bitmap bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
            
            // Compress to JPEG
            java.io.ByteArrayOutputStream outputStream = new java.io.ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream);
            bitmap.recycle();
            
            // Convert back to RGB
            byte[] jpegData = outputStream.toByteArray();
            Bitmap decompressedBitmap = android.graphics.BitmapFactory.decodeByteArray(
                    jpegData, 0, jpegData.length);
            
            if (decompressedBitmap == null) {
                Log.e(TAG, "Failed to decompress JPEG data");
                return data;
            }
            
            byte[] result = new byte[width * height * 3];
            int[] decompressedPixels = new int[width * height];
            decompressedBitmap.getPixels(decompressedPixels, 0, width, 0, 0, width, height);
            
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int pixel = decompressedPixels[y * width + x];
                    int index = (y * width + x) * 3;
                    result[index] = (byte) Color.red(pixel);
                    result[index + 1] = (byte) Color.green(pixel);
                    result[index + 2] = (byte) Color.blue(pixel);
                }
            }
            
            decompressedBitmap.recycle();
            return result;
        } catch (Exception e) {
            Log.e(TAG, "Error compressing image: " + e.getMessage());
            return data;
        }
    }
    
    /**
     * Optimizes image data for high-resolution screens
     * This method applies appropriate processing based on the image size
     * 
     * @param data Original image data
     * @param width Image width
     * @param height Image height
     * @param maxSize Maximum allowed size in bytes
     * @return Processed image data
     */
    public static byte[] optimizeForHighResolution(byte[] data, int width, int height, int maxSize) {
        if (data.length <= maxSize) {
            return data;
        }
        
        if (width > 1920 || height > 1080) {
            int newWidth = Math.max(1, (int)(width * 0.75));
            int newHeight = Math.max(1, (int)(height * 0.75));
            byte[] downsampledData = downsample(data, width, height, newWidth, newHeight);
            
            if (downsampledData.length <= maxSize) {
                return downsampledData;
            }
            
            return compressImage(downsampledData, newWidth, newHeight, 85);
        } else {
            return compressImage(data, width, height, 90);
        }
    }
}

public class Hyperion {
    // private final int TIMEOUT = 1000;
    // private final Socket mSocket;

    private final mMaxImageSize = 6220799;

    private static final String TAG = "Hyperion";
    private static final int SOCKET_TIMEOUT = 1000;
    private static final int MAX_UDP_PACKET_SIZE = 65507; // Maximum theoretical UDP packet size
    private static final int SAFE_UDP_PACKET_SIZE = 8192; // Safe size that works on most networks
    
    private DatagramSocket mSocket;
    private InetAddress mServerAddress;
    private int mServerPort;
    private final int mMaxImageSize;
    private boolean mConnected = false;

    public Hyperion(String address, int port) throws IOException {
        try {
            mServerAddress = InetAddress.getByName(address);
            mServerPort = port;
            
            // Create UDP socket
            mSocket = new DatagramSocket();
            mSocket.setSoTimeout(SOCKET_TIMEOUT);
            mConnected = true;
            
            Log.d(TAG, "Connected to Hyperion server via UDP: " + address + ":" + port);
        } catch (UnknownHostException e) {
            Log.e(TAG, "Unknown host: " + address, e);
            throw new IOException("Unknown host: " + address, e);
        } catch (SocketException e) {
            Log.e(TAG, "Socket error: " + e.getMessage(), e);
            throw new IOException("Socket error: " + e.getMessage(), e);
        }
    }


    @Override
    protected void finalize() throws Throwable {
        disconnect();
        super.finalize();
    }


    public boolean isConnected() {
        //noinspection ConstantConditions for some reason mSocket CAN be null sometimes
        return mSocket != null && mSocket.isConnected();
    }

    public void disconnect() throws IOException {
        if (isConnected()) {
            mSocket.close();
        }
    }

    public void clear(int priority) throws IOException {
        sendRequest(clearRequest(priority));
    }
    public static HyperionRequest clearRequest(int priority) {
        ClearRequest clearRequest = ClearRequest.newBuilder()
                .setPriority(priority)
                .build();

        return HyperionRequest.newBuilder()
                .setCommand(HyperionRequest.Command.CLEAR)
                .setExtension(ClearRequest.clearRequest, clearRequest)
                .build();
    }


    public void clearAll() throws IOException {
        sendRequest(clearAllRequest());
    }
    public static HyperionRequest clearAllRequest() {
        return HyperionRequest.newBuilder()
                .setCommand(HyperionRequest.Command.CLEARALL)
                .build();
    }


    public void setColor(int color, int priority) throws IOException {
        setColor(color, priority, -1);
    }
    public void setColor(int color, int priority, int duration_ms) throws IOException {
        sendRequest(setColorRequest(color, priority, duration_ms));
    }
    public static HyperionRequest setColorRequest(int color, int priority, int duration_ms) {
        ColorRequest colorRequest = ColorRequest.newBuilder()
                .setRgbColor(color)
                .setPriority(priority)
                .setDuration(duration_ms)
                .build();

        return HyperionRequest.newBuilder()
                .setCommand(HyperionRequest.Command.COLOR)
                .setExtension(ColorRequest.colorRequest, colorRequest)
                .build();
    }


    public void setImage(byte[] data, int width, int height, int priority) throws IOException {
        setImage(data, width, height, priority, -1);
    }

    public void setImage(byte[] data, int width, int height, int priority, int duration_ms) throws IOException {
        // For high-resolution screens, check if we need to optimize the image
        if (width > 1920 || height > 1080) {
            Log.d(TAG, "Processing high-resolution image: " + width + "x" + height + " (" + data.length + " bytes)");
        }

        if (mMaxImageSize > 0 && data.length > mMaxImageSize) {
            float scaleFactor = (float)Math.sqrt((float)mMaxImageSize / data.length);
            int newWidth = Math.max(1, (int)(width * scaleFactor));
            int newHeight = Math.max(1, (int)(height * scaleFactor));
            
            Log.d(TAG, "Downsampling to " + newWidth + "x" + newHeight);
            
            byte[] downsampledData = ImageProcessor.downsample(data, width, height, newWidth, newHeight);
            
            sendImageRequest(downsampledData, newWidth, newHeight, priority, duration_ms);
        } else {
            sendImageRequest(data, width, height, priority, duration_ms);
        }
    }

    public static HyperionRequest setImageRequest(byte[] data, int width, int height, int priority, int duration_ms) {
        ImageRequest imageRequest = ImageRequest.newBuilder()
                .setImagedata(ByteString.copyFrom(data))
                .setImagewidth(width)
                .setImageheight(height)
                .setPriority(priority)
                .setDuration(duration_ms)
                .build();

        return HyperionRequest.newBuilder()
                .setCommand(HyperionRequest.Command.IMAGE)
                .setExtension(ImageRequest.imageRequest, imageRequest)
                .build();
    }


    /**
     * Sends an image request, handling fragmentation for large images
     */
    private void sendImageRequest(byte[] data, int width, int height, int priority, int duration_ms) throws IOException {
        HyperionRequest request = setImageRequest(data, width, height, priority, duration_ms);
        int size = request.getSerializedSize();
        
        // If the request is small enough, send it directly
        if (size <= SAFE_UDP_PACKET_SIZE) {
            sendRequest(request);
            return;
        }
        
        // For large images, we need to fragment the data
        Log.d(TAG, "Large image (" + size + " bytes), fragmenting into multiple UDP packets");
        
        // Create a more efficient image request with compressed data if needed
        if (size > MAX_UDP_PACKET_SIZE * 5) { // Very large image
            byte[] optimizedData = ImageProcessor.compressImage(data, width, height, 85);
            if (optimizedData.length < data.length) {
                Log.d(TAG, "Compressed image from " + data.length + " to " + optimizedData.length + " bytes");
                sendImageRequest(optimizedData, width, height, priority, duration_ms);
                return;
            }
        }
        
        // Fragment the image data into multiple packets
        int maxDataPerPacket = SAFE_UDP_PACKET_SIZE - 100; // Leave room for headers
        int totalPackets = (data.length + maxDataPerPacket - 1) / maxDataPerPacket;
        
        for (int i = 0; i < totalPackets; i++) {
            int offset = i * maxDataPerPacket;
            int length = Math.min(maxDataPerPacket, data.length - offset);
            
            // Create a fragment of the image data
            byte[] fragment = Arrays.copyOfRange(data, offset, offset + length);
            
            // Create a request for this fragment
            // Note: This assumes the Hyperion server supports fragmented images
            // If not, you'll need to implement a custom protocol
            ImageRequest fragmentRequest = ImageRequest.newBuilder()
                    .setImagedata(ByteString.copyFrom(fragment))
                    .setImagewidth(width)
                    .setImageheight(height)
                    .setPriority(priority)
                    .setDuration(duration_ms)
                    .build();
            
            HyperionRequest fragmentedRequest = HyperionRequest.newBuilder()
                    .setCommand(HyperionRequest.Command.IMAGE)
                    .setExtension(ImageRequest.imageRequest, fragmentRequest)
                    .build();
            
            // Send this fragment
            sendRequest(fragmentedRequest);
            
            // Small delay between packets to avoid overwhelming the network
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Sends a request to the Hyperion server using UDP
     */
    public void sendRequest(HyperionRequest request) throws IOException {
        if (!isConnected()) {
            throw new IOException("Not connected to Hyperion server");
        }
        
        try {
            byte[] requestData = request.toByteArray();
            int size = requestData.length;
            
            // Create header (4 bytes for size)
            ByteBuffer buffer = ByteBuffer.allocate(4 + size);
            buffer.putInt(size);
            buffer.put(requestData);
            
            byte[] packetData = buffer.array();
            DatagramPacket packet = new DatagramPacket(
                    packetData, 
                    packetData.length, 
                    mServerAddress, 
                    mServerPort
            );
            
            // Send the packet
            mSocket.send(packet);
            
            // For UDP, we don't wait for a reply by default
            // But we can try to receive one if needed
            tryReceiveReply();
            
        } catch (IOException e) {
            Log.e(TAG, "Error sending UDP request: " + e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Attempts to receive a reply from the server
     * For UDP, this is optional and may not always work
     */
    private HyperionReply tryReceiveReply() {
        try {
            // Prepare buffer for receiving
            byte[] buffer = new byte[1024];
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            
            // Try to receive a response (with timeout)
            mSocket.receive(packet);
            
            // Process the response if we got one
            if (packet.getLength() >= 4) {
                ByteBuffer byteBuffer = ByteBuffer.wrap(packet.getData());
                int size = byteBuffer.getInt();
                
                if (size > 0 && size <= packet.getLength() - 4) {
                    byte[] data = new byte[size];
                    byteBuffer.get(data);
                    return HyperionReply.parseFrom(data);
                }
            }
            return null;
        } catch (SocketTimeoutException e) {
            // Timeout is expected for UDP, just return null
            return null;
        } catch (IOException e) {
            Log.d(TAG, "Error receiving UDP reply: " + e.getMessage());
            return null;
        }
    }
}