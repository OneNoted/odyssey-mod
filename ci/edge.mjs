import {readFileSync} from "node:fs";
import {createSecureServer} from "node:http2";
import {request} from "node:http";

const [cert, key, listen, port] = process.argv.slice(2);
const host = "127.0.0.1";
const idle = 100_000;
const edge = createSecureServer({cert: readFileSync(cert), key: readFileSync(key), allowHTTP1: true});
edge.on("session", session => session.setTimeout(idle, () => session.destroy()));

function forward(req, res) {
    const headers = {"cf-connecting-ip": host, "x-forwarded-for": host, "x-forwarded-proto": "https"};
    for (const [name, value] of Object.entries(req.headers)) {
        if (!name.startsWith(":") && !(name in headers)) headers[name] = value;
    }
    headers.host = req.headers[":authority"] ?? req.headers.host;
    if (req.method === "POST" && !Number(headers["content-length"])) {
        delete headers["content-length"];
        headers["transfer-encoding"] = "chunked";
    }
    const origin = request({host, port, path: req.url, method: req.method, headers, agent: false});
    origin.on("error", () => res.destroy());
    origin.setTimeout(idle, () => origin.destroy());
    return origin;
}

edge.on("request", (req, res) => {
    const origin = forward(req, res);
    origin.on("response", reply => {
        const headers = {...reply.headers};
        for (const key of ["connection", "transfer-encoding", "keep-alive"]) delete headers[key];
        console.log(req.httpVersion, req.method, origin.getHeader("transfer-encoding") ?? req.headers["content-length"] ?? "-", reply.statusCode);
        res.writeHead(reply.statusCode, headers);
        reply.pipe(res);
    });
    req.pipe(origin);
});

edge.on("upgrade", (req, socket, head) => {
    const origin = forward(req, socket);
    origin.on("response", reply => socket.end(`HTTP/1.1 ${reply.statusCode} Refused\r\nConnection: close\r\n\r\n`));
    origin.on("upgrade", (reply, upstream, tail) => {
        socket.setTimeout(idle, () => socket.destroy());
        socket.on("error", () => upstream.destroy()).on("close", () => upstream.destroy());
        upstream.on("error", () => socket.destroy()).on("close", () => socket.destroy());
        socket.write("HTTP/1.1 101 Switching Protocols\r\n");
        for (const [key, value] of Object.entries(reply.headers)) socket.write(`${key}: ${value}\r\n`);
        socket.write("\r\n");
        socket.write(tail);
        upstream.write(head);
        socket.pipe(upstream).pipe(socket);
    });
    origin.end();
});
edge.listen(Number(listen), host, () => console.log("ready"));
