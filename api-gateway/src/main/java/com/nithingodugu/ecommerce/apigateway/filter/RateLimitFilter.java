package com.nithingodugu.ecommerce.apigateway.filter;
@org.springframework.stereotype.Component
public class RateLimitFilter implements org.springframework.cloud.gateway.filter.GlobalFilter,org.springframework.core.Ordered {
 private final java.util.concurrent.ConcurrentHashMap<String,Bucket> buckets=new java.util.concurrent.ConcurrentHashMap<>();
 private record Bucket(long minute,int count){}
 public int getOrder(){return -5;}
 public reactor.core.publisher.Mono<Void> filter(org.springframework.web.server.ServerWebExchange exchange,org.springframework.cloud.gateway.filter.GatewayFilterChain chain){
  String path=exchange.getRequest().getURI().getPath();
  if(!exchange.getRequest().getMethod().equals(org.springframework.http.HttpMethod.POST) || !(path.startsWith("/auth/") || path.equals("/orders") || path.startsWith("/payments/pay/")))return chain.filter(exchange);
  long minute=System.currentTimeMillis()/60000;String peer=exchange.getRequest().getRemoteAddress()==null?"unknown":exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
  if(buckets.size()>10000)buckets.entrySet().removeIf(e->e.getValue().minute()<minute);
  String principal=exchange.getRequest().getHeaders().getFirst("X-USER-ID");
  String key=path.startsWith("/auth/")?peer+":auth":(principal==null?peer:principal)+":checkout";
  var bucket=buckets.compute(key,(k,previous)->previous==null || previous.minute()!=minute?new Bucket(minute,1):new Bucket(minute,previous.count()+1));
  if(bucket.count()>60){exchange.getResponse().setStatusCode(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS);exchange.getResponse().getHeaders().set("Retry-After","60");return exchange.getResponse().setComplete();}
  return chain.filter(exchange);
 }
}
