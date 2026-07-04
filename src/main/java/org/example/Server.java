package org.example;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;

import org.example.config.AppConfig;
import org.example.db.Database;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Server {
    private static final Logger LOG = LoggerFactory.getLogger(Server.class);
    private final int port;

    public Server(int port) {
        this.port = port;
    }

    public void start() throws InterruptedException {
        // two thread groups-> boss: handle new tcp connection
        EventLoopGroup bossGroup = new NioEventLoopGroup(1);
        // worker: handle request
        EventLoopGroup workerGroup = new NioEventLoopGroup();  // 8 core cpu then 16 workers...
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup) // assign boss and worker to the netty server
                    .channel(NioServerSocketChannel.class)
                    .handler(new LoggingHandler(LogLevel.INFO))
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline()
                                    .addLast(new HttpServerCodec()) // raw req converts into the full http request
                                    .addLast(new HttpObjectAggregator(64 * 1024)) // max http connection request size 64 kb
                                    .addLast(new HttpServerHandler());
                        }
                    });

            ChannelFuture future = bootstrap.bind(port).sync();
            LOG.info("Netty server started on http://localhost:{}", port);
            future.channel().closeFuture().sync(); // stays open until close the connection
        } finally {
            // cleans the thread and shutdown every thing
            bossGroup.shutdownGracefully();
            workerGroup.shutdownGracefully();
            Database.close();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        // Load & validate config up front so a missing/weak secret fails fast at startup.
        AppConfig.get();
        // Build the DB pool up front too; a bad connection fails fast here rather than on first request.
        Database.init();
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        new Server(port).start();
    }
}
